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
        Server(int id, String name, String config) { this.id = id; this.name = name; this.config = config; }
    }
    static final class Plan {
        final int id;
        final String name;
        final long quota, days, price;
        Plan(int id, String name, long quota, long days, long price) {
            this.id = id; this.name = name; this.quota = quota; this.days = days; this.price = price;
        }
    }
    static final class News {
        final int id;
        final String title, body;
        final long at;
        News(int id, String title, String body, long at) { this.id = id; this.title = title; this.body = body; this.at = at; }
    }
    static final class LogEntry {
        final long amount, balance, at;
        final String note;
        LogEntry(long amount, long balance, String note, long at) {
            this.amount = amount; this.balance = balance; this.note = note; this.at = at;
        }
    }
    static final class Payment {
        final long amount, at;
        final String status, ref;
        Payment(long amount, String status, String ref, long at) {
            this.amount = amount; this.status = status; this.ref = ref; this.at = at;
        }
    }

    private static final long SYNC_SECONDS = 10, REPORT_MS = 60_000;
    private static Account instance;

    static synchronized Account get(Context c) {
        if (instance == null) instance = new Account(c.getApplicationContext());
        return instance;
    }

    private final String url, publicKey, device;
    private final Vault vault;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ScheduledExecutorService net = Executors.newSingleThreadScheduledExecutor();
    private final ScheduledExecutorService sched = Executors.newSingleThreadScheduledExecutor();
    private ScheduledFuture<?> timer;
    private long lastReport, lastSaved;
    private int holders;

    // Guarded by "this".
    private String token, username, rev = "", status = "ok";
    private long quota, used, days, expiresAt, clockOffset, wallet;
    private int maxDevices = 5;
    private boolean gateway;
    private List<Server> servers = new ArrayList<>();
    private List<Plan> plans = new ArrayList<>();
    private List<News> news = new ArrayList<>();
    private List<LogEntry> log = new ArrayList<>();
    private List<Payment> payments = new ArrayList<>();
    private boolean billingLoaded;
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
        token = vault.get("token");
        username = vault.get("username");
        ledger = new Ledger(username == null ? null : vault.get("ledger." + username));
        try {
            String cached = vault.get("state");
            if (token != null && cached != null) apply(new JSONObject(cached));
            String saved = username == null ? null : vault.get("reports." + username);
            if (saved != null) applyReports(new JSONObject(saved));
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
    synchronized long wallet() { return wallet; }
    synchronized int maxDevices() { return maxDevices; }
    synchronized boolean gateway() { return gateway; }
    synchronized long remaining() { return Math.max(0, quota - used - ledger.pending()); }

    /** Whole days of subscription bought; shown before the countdown starts. */
    synchronized long days() { return days; }

    /** Bytes that the server has not counted yet. Shown only as an estimate. */
    synchronized long pending() { return ledger.pending(); }

    synchronized List<Server> servers() { return new ArrayList<>(servers); }
    synchronized List<Plan> plans() { return new ArrayList<>(plans); }
    synchronized List<News> news() { return new ArrayList<>(news); }
    synchronized List<LogEntry> log() { return new ArrayList<>(log); }
    synchronized List<Payment> payments() { return new ArrayList<>(payments); }
    synchronized boolean billingLoaded() { return billingLoaded; }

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
            timer = sched.scheduleWithFixedDelay(() -> { synchronized (this) { if (token == null) return; } net.execute(() -> sync(false)); }, 0, SYNC_SECONDS, TimeUnit.SECONDS);
    }

    synchronized void release() {
        if (holders > 0 && --holders == 0 && timer != null) timer.cancel(false);
    }

    interface Result { void done(String error); }
    interface PayResult { void done(String url, String error); }

    void login(String name, String password, Result result) {
        net.execute(() -> {
            String error = null;
            try {
                JSONObject r = Api.post(url, publicKey, new JSONObject()
                        .put("op", "login").put("username", name).put("password", password)
                        .put("device", device).put("model", Build.MANUFACTURER + " " + Build.MODEL));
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

    /** Sends a one-time code to the mobile number used as the username. */
    void forgot(String name, Result result) {
        net.execute(() -> {
            String error = null;
            try {
                JSONObject r = Api.post(url, publicKey, new JSONObject().put("op", "forgot").put("username", name));
                if (!r.optBoolean("ok")) error = text(r.optString("error"), r);
            } catch (Exception e) {
                error = "ارتباط با سایت برقرار نشد";
            }
            String failure = error;
            main.post(() -> result.done(failure));
        });
    }

    /** Sets a new password with the code from the SMS. */
    void reset(String name, String code, String password, Result result) {
        net.execute(() -> {
            String error = null;
            try {
                JSONObject r = Api.post(url, publicKey, new JSONObject().put("op", "reset")
                        .put("username", name).put("code", code).put("password", password));
                if (!r.optBoolean("ok")) error = text(r.optString("error"), r);
            } catch (Exception e) {
                error = "ارتباط با سایت برقرار نشد";
            }
            String failure = error;
            main.post(() -> result.done(failure));
        });
    }

    /** Buys a plan from the wallet; remaining quota and time are reset by the server. */
    void renew(int planId, Result result) {
        op("renew", body -> body.put("plan", planId), result);
    }

    /** Starts a wallet top-up and returns the gateway address. */
    void pay(long amount, PayResult result) {
        net.execute(() -> {
            String error = null, link = null;
            try {
                JSONObject r = Api.post(url, publicKey, new JSONObject().put("op", "pay").put("amount", amount));
                if (r.optBoolean("ok")) link = r.optString("url");
                else error = text(r.optString("error"), r);
            } catch (Exception e) {
                error = "ارتباط با سایت برقرار نشد";
            }
            String fError = error, fLink = link;
            main.post(() -> result.done(fLink, fError));
        });
    }

    /** Fetches the wallet ledger and payment history (also confirms a returning payment). */
    void reports(Result result) { op("reports", null, result); }

    /** Asks the server right now, reporting any pending traffic too. */
    void refresh() { net.execute(() -> sync(true)); }

    private interface Fill { void fill(JSONObject body) throws JSONException; }

    private void op(String kind, Fill fill, Result result) {
        net.execute(() -> {
            String error = null;
            try {
                JSONObject request = new JSONObject().put("op", kind);
                if (fill != null) fill.fill(request);
                JSONObject r = postTokened(request);
                if (r == null) { error = "وارد حساب خود شوید"; }
                else if (!r.optBoolean("ok")) error = text(r.optString("error"), r);
            } catch (Exception e) {
                error = "ارتباط با سایت برقرار نشد";
            }
            String failure = error;
            main.post(() -> {
                result.done(failure);
                changed();
            });
        });
    }

    void logout() {
        net.execute(() -> {
            report("logout");
            synchronized (this) { forget(); }
            changed();
        });
    }

    synchronized void startSession(String id) { runningSession = id; }

    /** Counts traffic of the running session; saved at most every few seconds. */
    synchronized void addTraffic(long up, long down) {
        if (runningSession == null || up + down <= 0) return;
        try {
            ledger.add(runningSession, up, down);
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
        net.execute(() -> sync(true));
    }

    private synchronized void save() {
        if (username != null) vault.put("ledger." + username, ledger.toString());
        lastSaved = System.currentTimeMillis();
    }

    private void sync(boolean reportNow) {
        synchronized (this) { if (token == null) return; }
        boolean due = reportNow || System.currentTimeMillis() - lastReport >= REPORT_MS;
        report(due ? "sync+usage" : "sync");
        changed();
    }

    /** Network thread only. */
    private void report(String kind) {
        try {
            JSONObject request = new JSONObject().put("op", kind.equals("logout") ? "logout" : "sync");
            JSONArray sent = new JSONArray();
            synchronized (this) {
                if (token == null) return;
                if (!kind.equals("sync")) sent = ledger.report();
                request.put("token", token).put("rev", rev).put("usage", sent);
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
                if (!kind.equals("sync")) lastReport = System.currentTimeMillis();
                save();
                if (r.has("user")) apply(r);
            }
        } catch (Exception e) {
            // Never log the request: it carries the token.
            Log.w("HVPN", "sync failed: " + e.getClass().getSimpleName());
            synchronized (this) { online = false; }
        }
    }

    /** Sends an op that needs the session token and applies the returned state. */
    private JSONObject postTokened(JSONObject body) throws Exception {
        JSONObject request;
        synchronized (this) {
            if (token == null) return null;
            request = new JSONObject(body.toString()).put("token", token).put("rev", rev);
        }
        JSONObject r = Api.post(url, publicKey, request);
        synchronized (this) {
            online = true;
            if (r.optBoolean("ok")) {
                if (r.has("user")) apply(r);
            } else if (r.optString("error").equals("auth")) {
                forget();
            } else if (r.optString("error").equals("disabled")) {
                kick();
            }
            return r;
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
        wallet = u.optLong("wallet");
        maxDevices = u.optInt("max_devices", 5);
        if (r.has("fresh_offset")) clockOffset = r.getLong("fresh_offset");
        else if (r.has("now")) clockOffset = r.getLong("now") - System.currentTimeMillis() / 1000;
        if (r.has("gateway")) gateway = r.getBoolean("gateway");
        if (r.has("plans")) {
            List<Plan> next = new ArrayList<>();
            JSONArray list = r.getJSONArray("plans");
            for (int i = 0; i < list.length(); i++) {
                JSONObject p = list.getJSONObject(i);
                next.add(new Plan(p.getInt("id"), p.getString("name"), p.getLong("quota"),
                        p.getLong("days"), p.getLong("price")));
            }
            plans = next;
        }
        if (r.has("news")) {
            List<News> next = new ArrayList<>();
            JSONArray list = r.getJSONArray("news");
            for (int i = 0; i < list.length(); i++) {
                JSONObject n = list.getJSONObject(i);
                next.add(new News(n.getInt("id"), n.optString("title"), n.optString("body"), n.optLong("at")));
            }
            news = next;
        }
        if (r.has("log") && r.has("payments")) {
            JSONObject rep = new JSONObject().put("log", r.getJSONArray("log"))
                    .put("payments", r.getJSONArray("payments"));
            applyReports(rep);
            if (username != null) vault.put("reports." + username, rep.toString());
        }
        JSONArray list = r.optJSONArray("servers");
        if (list != null) {
            List<Server> next = new ArrayList<>();
            for (int i = 0; i < list.length(); i++) {
                JSONObject s = list.getJSONObject(i);
                next.add(new Server(s.getInt("id"), s.getString("name"), s.getString("config")));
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
        JSONArray pl = new JSONArray(), nw = new JSONArray();
        for (Plan p : plans)
            pl.put(new JSONObject().put("id", p.id).put("name", p.name).put("quota", p.quota)
                    .put("days", p.days).put("price", p.price));
        for (News n : news)
            nw.put(new JSONObject().put("id", n.id).put("title", n.title).put("body", n.body).put("at", n.at));
        JSONObject cached = new JSONObject().put("status", status).put("fresh_offset", clockOffset)
                .put("now", System.currentTimeMillis() / 1000 + clockOffset)
                .put("gateway", gateway).put("user", u).put("plans", pl).put("news", nw)
                .put("servers", all).put("rev", rev);
        vault.put("state", cached.toString());
    }

    private synchronized void applyReports(JSONObject rep) throws JSONException {
        List<LogEntry> nl = new ArrayList<>();
        JSONArray a = rep.optJSONArray("log");
        for (int i = 0; a != null && i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            nl.add(new LogEntry(o.optLong("amount"), o.optLong("balance"), o.optString("note"), o.optLong("at")));
        }
        List<Payment> np = new ArrayList<>();
        JSONArray b = rep.optJSONArray("payments");
        for (int i = 0; b != null && i < b.length(); i++) {
            JSONObject o = b.getJSONObject(i);
            np.add(new Payment(o.optLong("amount"), o.optString("status"), o.optString("ref"), o.optLong("at")));
        }
        log = nl;
        payments = np;
        billingLoaded = true;
    }

    /** Turns a server error code into a sentence for the screen. */
    synchronized String text(String code, JSONObject r) {
        switch (code) {
            case "credentials": return "نام کاربری یا رمز نادرست است";
            case "locked": return "تلاش زیاد؛ کمی بعد دوباره امتحان کنید";
            case "disabled": return "حساب شما توسط مدیر غیرفعال شده است";
            case "devices": return "سقف دستگاه‌های مجاز (" + r.optInt("max", 5) + " دستگاه) پر شده است";
            case "update": return "نسخهٔ برنامه قدیمی است؛ نسخهٔ جدید را نصب کنید";
            case "sms": return "ارسال پیامک در سایت هنوز تنظیم نشده است";
            case "code": return "کد نادرست یا منقضی شده است";
            case "weak": return "رمز باید حداقل ۶ نویسه باشد";
            case "plan": return "این بسته دیگر در دسترس نیست";
            case "funds": return "موجودی کیف پول کافی نیست؛ اول کیف پول را شارژ کنید";
            case "amount": return "مبلغ شارژ باید بین ۱۰ هزار تا ۵۰ میلیون تومان باشد";
            case "gateway": return "درگاه پرداخت در سایت هنوز تنظیم نشده است";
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
        wallet = 0;
        gateway = false;
        billingLoaded = false;
        servers = new ArrayList<>();
        plans = new ArrayList<>();
        news = new ArrayList<>();
        log = new ArrayList<>();
        payments = new ArrayList<>();
        pinned = -1;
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
