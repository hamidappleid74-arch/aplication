package com.hvpn.app;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * The signed-in user, shared by the screen and the VPN service. Asks the site for servers every
 * 10 seconds and reports traffic every minute while either of them needs it.
 */
final class Account {
    static final class Server {
        final int id;
        final String name, config;
        Server(int id, String name, String config) { this.id = id; this.name = name; this.config = config; }
    }

    private static final long SYNC_SECONDS = 10, REPORT_MS = 60_000;
    private static Account instance;

    static synchronized Account get(Context c) {
        if (instance == null) instance = new Account(c.getApplicationContext());
        return instance;
    }

    private final String url, publicKey;
    private final Vault vault;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ScheduledExecutorService net = Executors.newSingleThreadScheduledExecutor();
    private ScheduledFuture<?> timer;
    private long lastReport, lastSaved;
    private int holders;

    // Guarded by "this".
    private String token, username, rev = "", status = "ok";
    private long quota, used, days, expiresAt, clockOffset;
    private List<Server> servers = new ArrayList<>();
    private Ledger ledger;
    private String runningSession;
    private boolean online = true;
    private int pinned = -1;

    Runnable screenListener, serviceListener;

    private Account(Context c) {
        url = c.getString(R.string.api_url);
        publicKey = c.getString(R.string.server_public_key).trim();
        vault = new Vault(c);
        token = vault.get("token");
        username = vault.get("username");
        ledger = new Ledger(username == null ? null : vault.get("ledger." + username));
        try {
            String cached = vault.get("state");
            if (token != null && cached != null) apply(new JSONObject(cached));
        } catch (JSONException e) {
            Log.w("HVPN", "bad cache", e);
        }
    }

    boolean configured() { return !publicKey.isEmpty(); }
    synchronized boolean signedIn() { return token != null; }
    synchronized String username() { return username; }
    synchronized boolean online() { return online; }
    synchronized long quota() { return quota; }
    synchronized long remaining() { return Math.max(0, quota - used - ledger.pending()); }
    synchronized long days() { return days; }
    synchronized List<Server> servers() { return new ArrayList<>(servers); }

    /** Server chosen by hand, or -1 for automatic. */
    synchronized int pinned() { return pinned; }
    synchronized void pin(int id) { pinned = id; }

    /** Seconds left, or -1 while the countdown has not started. */
    synchronized long secondsLeft() {
        return expiresAt == 0 ? -1 : Math.max(0, expiresAt - (System.currentTimeMillis() / 1000 + clockOffset));
    }

    /** Why the user may not connect, or null. */
    synchronized String blocked() {
        if (token == null) return "وارد حساب خود شوید";
        if (status.equals("disabled")) return "حساب شما غیرفعال است";
        if (status.equals("expired") || secondsLeft() == 0) return "زمان اشتراک شما تمام شده است";
        if (remaining() == 0) return "حجم شما تمام شده است";
        return null;
    }

    /** The screen and the service each hold the sync loop while they are alive. */
    synchronized void hold() {
        if (holders++ == 0)
            timer = net.scheduleWithFixedDelay(() -> sync(false), 0, SYNC_SECONDS, TimeUnit.SECONDS);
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
                        .put("op", "login").put("username", name).put("password", password));
                if (r.optBoolean("ok")) {
                    synchronized (this) {
                        token = r.getString("token");
                        username = r.getJSONObject("user").getString("username");
                        ledger = new Ledger(vault.get("ledger." + username));
                        vault.put("token", token);
                        vault.put("username", username);
                        apply(r);
                        online = true;
                    }
                } else {
                    String code = r.optString("error");
                    error = code.equals("credentials") ? "نام کاربری یا رمز نادرست است"
                            : code.equals("locked") ? "تلاش زیاد؛ ۱۵ دقیقه بعد امتحان کنید" : "خطای سرور";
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
                    if (r.optString("error").equals("auth")) forget();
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

    /** Takes a login or sync answer (or the cached copy of one). */
    private synchronized void apply(JSONObject r) throws JSONException {
        JSONObject u = r.getJSONObject("user");
        status = r.getString("status");
        quota = u.getLong("quota");
        used = u.getLong("used");
        days = u.getLong("days");
        expiresAt = u.isNull("expires_at") ? 0 : u.getLong("expires_at");
        if (r.has("fresh_offset")) clockOffset = r.getLong("fresh_offset");
        else clockOffset = r.getLong("now") - System.currentTimeMillis() / 1000;
        JSONArray list = r.optJSONArray("servers");
        if (list != null) {
            List<Server> next = new ArrayList<>();
            for (int i = 0; i < list.length(); i++) {
                JSONObject s = list.getJSONObject(i);
                next.add(new Server(s.getInt("id"), s.getString("name"), s.getString("config")));
            }
            servers = next;
            rev = r.getString("rev");
        }
        JSONArray all = new JSONArray();
        for (Server s : servers)
            all.put(new JSONObject().put("id", s.id).put("name", s.name).put("config", s.config));
        vault.put("state", new JSONObject().put("status", status).put("fresh_offset", clockOffset)
                .put("user", u).put("servers", all).put("rev", rev).toString());
    }

    private void forget() {
        save();
        token = null;
        rev = "";
        status = "ok";
        quota = used = days = expiresAt = 0;
        servers = new ArrayList<>();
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
