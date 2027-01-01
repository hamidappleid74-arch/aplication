package com.hvpn.app;

import android.content.Context;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * The signed-in user, shared by the screen and the VPN service. Asks the site for servers every
 * 10 seconds and reports traffic every minute while either of them needs it. Usage and remaining
 * time always come from the server, never from the phone, so clearing the cache changes nothing.
 */
final class Account {
    static final class Server {
        final int id;
        final String name, config;
        /** Cap for this user on this server, or 0; "left" already includes traffic not yet reported. */
        final long limit, left;
        Server(int id, String name, String config, long limit, long left) {
            this.id = id; this.name = name; this.config = config; this.limit = limit; this.left = left;
        }
        boolean full() { return config.isEmpty() || (limit > 0 && left <= 0); }
    }
    static final class News {
        final int id;
        final String title, body;
        final long at;
        News(int id, String title, String body, long at) { this.id = id; this.title = title; this.body = body; this.at = at; }
    }
    private static final long SYNC_SECONDS = 8;
    private static Account instance;

    static synchronized Account get(Context c) {
        if (instance == null) instance = new Account(c.getApplicationContext());
        return instance;
    }

    private final String url, publicKey, device, model;
    // مصرف نمایشی: با شمارش گوشی پیوسته بالا می‌رود و با عقب‌ماندن سرور برنمی‌گردد.
    private long localUsed = -1, lastServerUsed, shownQuota, lastTraffic;
    private List<String> deviceNames = new ArrayList<>();
    private final Vault vault;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ScheduledExecutorService net = Executors.newSingleThreadScheduledExecutor();
    private final ScheduledExecutorService sched = Executors.newSingleThreadScheduledExecutor();
    private ScheduledFuture<?> timer;
    private long lastSaved;
    private volatile boolean syncing;
    private int holders;

    // Guarded by "this".
    private String token, username, rev = "", status = "ok";
    private long quota, used, days, expiresAt, clockOffset;
    private int maxDevices = 5;
    private List<Server> servers = new ArrayList<>();
    private List<News> news = new ArrayList<>();
    private JSONArray limits = new JSONArray();
    private boolean checkPayment;
    private int runningServer;
    private int seenNews;
    private Ledger ledger;
    private String runningSession;
    private boolean online = true;
    private int pinned = -1;

    Runnable screenListener, serviceListener;

    /** Why the user was signed out by the server, shown once on the login screen. */
    private String notice;
    synchronized String takeNotice() { String n = notice; notice = null; return n; }

    private Account(Context c) {
        url = c.getString(R.string.api_url);
        publicKey = c.getString(R.string.server_public_key).trim();
        vault = new Vault(c);
        device = deviceId(c, vault);
        model = modelName(c);
        token = vault.get("token");
        username = vault.get("username");
        ledger = new Ledger(username == null ? null : vault.get("ledger." + username));
        try {
            String cached = vault.get("state");
            if (token != null && cached != null) apply(new JSONObject(cached));
            if (username != null) {
                String s = vault.get("seen." + username);
                if (s != null) seenNews = Integer.parseInt(s);
            }
        } catch (Exception e) {
            Log.w("HVPN", "bad cache", e);
        }
    }

    /** A stable 64-hex id for this installation, so the server can count devices. */
    private static String deviceId(Context c, Vault vault) {
        String saved = vault.get("device_id");
        if (saved != null && saved.matches("[0-9a-f]{64}")) return saved;
        String raw = null;
        try {
            raw = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ANDROID_ID);
        } catch (Exception e) {
            Log.w("HVPN", "android id", e);
        }
        if (raw == null || raw.isEmpty()) raw = UUID.randomUUID().toString();
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest(("hvpn:" + raw).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format("%02x", b));
            saved = sb.toString();
        } catch (Exception e) {
            saved = UUID.randomUUID().toString().replace("-", "")
                    + UUID.randomUUID().toString().replace("-", "");
        }
        vault.put("device_id", saved);
        return saved;
    }

    boolean configured() { return !publicKey.isEmpty(); }
    synchronized boolean signedIn() { return token != null; }
    synchronized String username() { return username; }
    synchronized boolean online() { return online; }
    synchronized long quota() { return quota; }
    synchronized long used() { return used; }
    synchronized int maxDevices() { return maxDevices; }
    synchronized long remaining() {
        long now = System.currentTimeMillis();
        // دورهٔ تازه، تغییر حجم یا سه دقیقه بدون مصرف: از عدد سرور شروع می‌شود.
        if (localUsed < 0 || quota != shownQuota || used < lastServerUsed || now - lastTraffic > 180000)
            localUsed = used + ledger.pending();
        else localUsed = Math.max(localUsed, used);
        lastServerUsed = used;
        shownQuota = quota;
        return Math.max(0, quota - localUsed);
    }

    synchronized List<String> devices() { return new ArrayList<>(deviceNames); }
    synchronized int deviceLimit() { return maxDevices; }

    /** e.g. "Samsung Galaxy A54 5G", "Xiaomi Redmi Note 12". */
    private static String modelName(Context c) {
        String name = Settings.Global.getString(c.getContentResolver(), "device_name");
        if (name == null || name.trim().isEmpty()) name = Build.MODEL;
        String brand = Build.MANUFACTURER;
        if (!brand.isEmpty()) brand = brand.substring(0, 1).toUpperCase(java.util.Locale.US) + brand.substring(1);
        return name.toLowerCase(java.util.Locale.US).startsWith(brand.toLowerCase(java.util.Locale.US))
                ? name : brand + " " + name;
    }

    /** Whole days of subscription bought; shown before the countdown starts. */
    synchronized long days() { return days; }

    /** Bytes that the server has not counted yet. Shown only as an estimate. */
    synchronized long pending() { return ledger.pending(); }

    /** All servers given to this user, with what is left of each cap. */
    synchronized List<Server> servers() {
        List<Server> out = new ArrayList<>();
        for (Server s : servers) {
            long limit = 0, left = 0;
            for (int i = 0; i < limits.length(); i++) {
                JSONObject l = limits.optJSONObject(i);
                if (l != null && l.optInt("id") == s.id) {
                    limit = l.optLong("limit");
                    left = Math.max(0, limit - l.optLong("used") - ledger.pending(s.id));
                }
            }
            out.add(new Server(s.id, s.name, s.config, limit, left));
        }
        return out;
    }

    /** Servers that can be connected to now. */
    synchronized List<Server> usableServers() {
        List<Server> out = servers();
        out.removeIf(Server::full);
        return out;
    }

    synchronized List<News> news() { return new ArrayList<>(news); }
    /** Announcements the user has not opened yet, newest first. */
    synchronized List<News> unreadNews() {
        List<News> out = new ArrayList<>();
        for (News n : news) if (n.id > seenNews) out.add(n);
        Collections.reverse(out);
        return out;
    }

    synchronized void markNewsSeen() {
        int max = seenNews;
        for (News n : news) max = Math.max(max, n.id);
        if (max != seenNews) {
            seenNews = max;
            if (username != null) vault.put("seen." + username, String.valueOf(max));
        }
    }

    /** Server chosen by hand, or -1 for automatic. */
    synchronized int pinned() { return pinned; }
    synchronized void pin(int id) { pinned = id; }

    /** Seconds left, or -1 while the countdown has not started. */
    synchronized long secondsLeft() {
        return expiresAt == 0 ? -1 : Math.max(0, expiresAt - (System.currentTimeMillis() / 1000 + clockOffset));
    }

    /** Remaining time split into days and seconds; -1 day while not started. */
    synchronized long[] timeLeft() {
        long s = secondsLeft();
        if (s < 0) return new long[]{-1, 0};
        return new long[]{s / 86400, s % 86400};
    }

    /** Why the user may not connect, or null. A zero quota or zero time always stops it. */
    synchronized String blocked() {
        if (token == null) return "وارد حساب خود شوید";
        if (status.equals("disabled")) return "حساب شما توسط مدیر غیرفعال شده است";
        if (status.equals("expired") || (expiresAt > 0 && secondsLeft() == 0))
            return "زمان اشتراک شما تمام شده است؛ برای ادامه اشتراک را تمدید کنید";
        if (status.equals("quota") || quota <= 0 || used + ledger.pending() >= quota)
            return "حجم شما تمام شده است؛ برای ادامه اشتراک را تمدید کنید";
        return null;
    }

    /** The screen and the service each hold the sync loop while they are alive. */
    synchronized void hold() {
        if (holders++ == 0)
            timer = sched.scheduleWithFixedDelay(() -> {
                synchronized (this) { if (token == null) return; }
                // A slow connection must not pile up requests.
                if (syncing) return;
                syncing = true;
                net.execute(() -> {
                    sync();
                    syncing = false;
                });
            }, 0, SYNC_SECONDS, TimeUnit.SECONDS);
    }

    synchronized void release() {
        if (holders > 0 && --holders == 0 && timer != null) timer.cancel(false);
    }

    interface Result { void done(String error); }

    void login(String name, String password, Result result) {
        net.execute(() -> {
            String error = null;
            try {
                JSONObject r = Api.post(url, publicKey, new JSONObject()
                        .put("op", "login").put("username", name).put("password", password)
                        .put("v", 2).put("device", device).put("model", model));
                if (r.optBoolean("ok")) {
                    synchronized (this) {
                        token = r.getString("token");
                        username = r.getJSONObject("user").getString("username");
                        ledger = new Ledger(vault.get("ledger." + username));
                        vault.put("token", token);
                        vault.put("username", username);
                        String s = vault.get("seen." + username);
                        if (s == null) {
                            int max = 0;
                            JSONArray list = r.optJSONArray("news");
                            for (int i = 0; list != null && i < list.length(); i++)
                                max = Math.max(max, list.getJSONObject(i).optInt("id"));
                            seenNews = max;
                            vault.put("seen." + username, String.valueOf(max));
                        } else {
                            seenNews = Integer.parseInt(s);
                        }
                        apply(r);
                        online = true;
                    }
                } else {
                    error = text(r.optString("error"), r);
                }
            } catch (Exception e) {
                Log.w("HVPN", "login failed: " + e.getClass().getSimpleName());
                error = "ارتباط با سایت برقرار نشد";
            }
            String failure = error;
            main.post(() -> {
                result.done(failure);
                changed();
            });
        });
    }

    /** Asks the server right now; after a payment it also confirms it. */
    void refresh(boolean payment) {
        synchronized (this) { checkPayment |= payment; }
        net.execute(this::sync);
    }

    void logout() {
        net.execute(() -> {
            report("logout");
            synchronized (this) { forget(); }
            changed();
        });
    }

    synchronized void startSession(String id, int serverId) {
        runningSession = id;
        runningServer = serverId;
    }

    /** Counts traffic of the running session; saved at most every few seconds. */
    synchronized void addTraffic(long up, long down) {
        if (runningSession == null || up + down <= 0) return;
        remaining(); // مبنا پیش از افزودن مصرف تازه
        localUsed += up + down;
        lastTraffic = System.currentTimeMillis();
        try {
            ledger.add(runningSession, runningServer, up, down);
        } catch (JSONException e) {
            Log.w("HVPN", "ledger", e);
        }
        if (System.currentTimeMillis() - lastSaved > 5000) save();
    }

    void endSession() {
        synchronized (this) {
            runningSession = null;
            save();
        }
        net.execute(this::sync);
    }

    private synchronized void save() {
        if (username != null) vault.put("ledger." + username, ledger.toString());
        lastSaved = System.currentTimeMillis();
    }

    private void sync() {
        synchronized (this) { if (token == null) return; }
        report("sync");
        changed();
    }

    /** Network thread only. */
    private void report(String kind) {
        try {
            JSONObject request = new JSONObject().put("op", kind.equals("logout") ? "logout" : "sync");
            JSONArray sent = new JSONArray();
            synchronized (this) {
                if (token == null) return;
                sent = ledger.report();
                request.put("token", token).put("rev", rev).put("usage", sent).put("v", 2).put("model", model);
                if (checkPayment) request.put("check", 1);
            }
            JSONObject r = Api.post(url, publicKey, request);
            synchronized (this) {
                online = true;
                if (!r.optBoolean("ok")) {
                    String code = r.optString("error");
                    if (code.equals("auth")) forget();
                    else if (code.equals("disabled")) kick();
                    return;
                }
                ledger.confirm(sent, runningSession);
                if (request.has("check")) checkPayment = false;
                save();
                if (r.has("user")) apply(r);
            }
        } catch (Exception e) {
            // Never log the request: it carries the token.
            Log.w("HVPN", "sync failed: " + e.getClass().getSimpleName());
            synchronized (this) { online = false; }
        }
    }

    /** Takes a login or sync answer (or the cached copy of one). */
    private synchronized void apply(JSONObject r) throws JSONException {
        if (!r.has("user")) return;
        JSONObject u = r.getJSONObject("user");
        status = r.optString("status", "ok");
        quota = u.getLong("quota");
        used = u.getLong("used");
        days = u.getLong("days");
        expiresAt = u.isNull("expires_at") ? 0 : u.getLong("expires_at");
        maxDevices = u.optInt("max_devices", 5);
        JSONArray dv = r.optJSONArray("devices");
        if (dv != null) {
            List<String> names = new ArrayList<>();
            for (int i = 0; i < dv.length(); i++) names.add(dv.getString(i));
            deviceNames = names;
        }
        if (r.has("fresh_offset")) clockOffset = r.getLong("fresh_offset");
        else if (r.has("now")) clockOffset = r.getLong("now") - System.currentTimeMillis() / 1000;
        if (r.has("limits")) limits = r.getJSONArray("limits");
        if (r.has("news")) {
            List<News> next = new ArrayList<>();
            JSONArray list = r.getJSONArray("news");
            for (int i = 0; i < list.length(); i++) {
                JSONObject n = list.getJSONObject(i);
                next.add(new News(n.getInt("id"), n.optString("title"), n.optString("body"), n.optLong("at")));
            }
            news = next;
        }
        JSONArray list = r.optJSONArray("servers");
        // While connected, an empty list from a failing host must not wipe the servers.
        // rev stays unchanged, so the list is asked for again on the next sync.
        boolean keep = list != null && list.length() == 0 && status.equals("ok")
                && runningSession != null && !servers.isEmpty();
        if (list != null && !keep) {
            List<Server> next = new ArrayList<>();
            for (int i = 0; i < list.length(); i++) {
                JSONObject s = list.getJSONObject(i);
                next.add(new Server(s.getInt("id"), s.getString("name"), s.getString("config"), 0, 0));
            }
            servers = next;
            rev = r.optString("rev", rev);
        }
        // A user without time or quota never keeps old configs on the phone.
        if (!status.equals("ok")) servers = new ArrayList<>();
        if (!status.equals("ok") && pinned != -1 && servers.isEmpty()) pinned = -1;
        JSONArray all = new JSONArray();
        for (Server s : servers)
            all.put(new JSONObject().put("id", s.id).put("name", s.name).put("config", s.config));
        JSONArray nw = new JSONArray();
        for (News n : news)
            nw.put(new JSONObject().put("id", n.id).put("title", n.title).put("body", n.body).put("at", n.at));
        JSONObject cached = new JSONObject().put("status", status).put("fresh_offset", clockOffset)
                .put("now", System.currentTimeMillis() / 1000 + clockOffset)
                .put("user", u).put("news", nw)
                .put("servers", all).put("devices", new JSONArray(deviceNames)).put("limits", limits).put("rev", rev);
        vault.put("state", cached.toString());
    }

    /** Turns a server error code into a sentence for the screen. */
    synchronized String text(String code, JSONObject r) {
        switch (code) {
            case "credentials": return "نام کاربری یا رمز نادرست است";
            case "locked": return "تلاش زیاد؛ کمی بعد دوباره امتحان کنید";
            case "disabled": return "حساب شما توسط مدیر غیرفعال شده است";
            case "devices": return "سقف دستگاه‌های مجاز (" + r.optInt("max", 5) + " دستگاه) پر شده است";
            case "update": return "نسخهٔ برنامه قدیمی است؛ نسخهٔ جدید را نصب کنید";
            case "auth": return "نشست شما منقضی شد؛ دوباره وارد شوید";
            default: return "خطای سرور";
        }
    }

    private void kick() {
        notice = "حساب شما توسط مدیر غیرفعال شده است";
        forget();
    }

    private void forget() {
        save();
        token = null;
        rev = "";
        status = "ok";
        quota = used = days = expiresAt = 0;
        limits = new JSONArray();
        servers = new ArrayList<>();
        news = new ArrayList<>();
        pinned = -1;
        localUsed = -1;
        deviceNames = new ArrayList<>();
        vault.put("token", null);
        vault.put("state", null);
    }

    private void changed() {
        main.post(() -> {
            if (serviceListener != null) serviceListener.run();
            if (screenListener != null) screenListener.run();
        });
    }
}
