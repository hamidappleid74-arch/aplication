package com.hvpn.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.net.VpnService;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.util.Log;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import go.Seq;
import libv2ray.CoreCallbackHandler;
import libv2ray.CoreController;
import libv2ray.Libv2ray;

/** Owns the TUN interface and the Xray core, and runs the real delay test. */
public final class HvpnService extends VpnService {
    static final String ACTION_CONNECT = "com.hvpn.app.CONNECT";
    static final String ACTION_STOP = "com.hvpn.app.STOP";
    static final String ACTION_TEST = "com.hvpn.app.TEST";

    enum State { OFF, CONNECTING, ON }

    static final long NOT_TESTED = 0, TESTING = -1, FAILED = -2;

    // UI state. Written and read on the main thread only.
    static State state = State.OFF;
    static long delayMs = NOT_TESTED;
    static String error;
    static Runnable listener;
    static int currentServer = -1;

    private static final String TAG = "HVPN";
    private static final String CHANNEL = "vpn";
    private static final String[] TEST_URLS = {
            "https://www.gstatic.com/generate_204", "https://cp.cloudflare.com/generate_204"};

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ExecutorService tester = Executors.newSingleThreadExecutor();
    private CoreController core;
    private ParcelFileDescriptor tun;
    private int lastStartId;
    private int session; // main thread only; makes results of old sessions void
    private Account account;
    private Prober prober;
    private String currentConfig; // main thread only
    private boolean switching;    // main thread only
    private static final long STATS_MS = 1000, RECHECK_MS = 60_000;

    private final Runnable statsTick = new Runnable() {
        @Override public void run() {
            if (state != State.ON) return;
            worker.execute(HvpnService.this::countTraffic);
            String blocked = account.blocked();
            if (blocked != null) {
                stop(blocked);
                return;
            }
            leaveFullServer();
            main.postDelayed(this, STATS_MS);
        }
    };
    private final Runnable recheck = new Runnable() {
        @Override public void run() {
            if (state != State.ON) return;
            int id = session;
            prober.test(account.usableServers(), () -> { if (id == session) reconsider(); });
            main.postDelayed(this, RECHECK_MS);
        }
    };

    @Override public void onCreate() {
        super.onCreate();
        Seq.setContext(getApplicationContext());
        prober = Prober.get(this); // also initializes the core environment
        account = Account.get(this);
        account.serviceListener = this::onSynced;
        account.hold();
        core = Libv2ray.newCoreController(new CoreCallbackHandler() {
            @Override public long startup() { return 0; }
            @Override public long shutdown() { return 0; }
            @Override public long onEmitStatus(long code, String message) { return 0; }
        });
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel(CHANNEL, "وضعیت اتصال", NotificationManager.IMPORTANCE_LOW));
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        lastStartId = startId;
        String action = intent == null ? null : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            disconnect();
            return START_NOT_STICKY;
        }
        if (ACTION_TEST.equals(action)) {
            if (state == State.ON) testDelay(session);
            else if (state == State.OFF) stopSelf(startId);
            return START_NOT_STICKY;
        }
        // A new server choice while connected switches without dropping the tunnel.
        if (state == State.ON) {
            reconsider();
            return START_STICKY;
        }
        // Explicit connect, or a start by Android's always-on VPN.
        connect();
        return START_STICKY;
    }

    private void connect() {
        int id = ++session;
        stopTimers();
        update(State.CONNECTING, NOT_TESTED, null);
        if (Build.VERSION.SDK_INT >= 34)
            startForeground(1, notification("در حال تست سرورها…"), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else
            startForeground(1, notification("در حال تست سرورها…"));
        String blocked = account.blocked();
        if (blocked != null || account.usableServers().isEmpty()) {
            finish(blocked != null ? blocked : account.servers().isEmpty() ? "هنوز سروری دریافت نشده است"
                    : "محدودیت مصرف سرورهای شما تمام شده است");
            return;
        }
        // Every connect starts with a fresh test of all servers.
        prober.test(account.usableServers(), () -> { if (id == session) start(id); });
    }

    private Account.Server chosen(int current) {
        java.util.List<Account.Server> servers = account.usableServers();
        java.util.List<Integer> ids = new java.util.ArrayList<>();
        for (Account.Server s : servers) ids.add(s.id);
        int best = Selector.choose(ids, prober.delays(), current, account.pinned());
        for (Account.Server s : servers) if (s.id == best) return s;
        return null;
    }

    private void start(int id) {
        Account.Server server = chosen(-1);
        if (server == null) {
            finish("سروری در دسترس نیست");
            return;
        }
        worker.execute(() -> {
            String err = null;
            try {
                teardown();
                Builder builder = new Builder().setSession("HVPN").setMtu(1500)
                        .addAddress("172.19.0.1", 30).addRoute("0.0.0.0", 0).addDnsServer("1.1.1.1").addDnsServer("8.8.8.8")
                        // Keeps Xray's own connection to the server out of the TUN.
                        .addDisallowedApplication(getPackageName());
                if (Build.VERSION.SDK_INT >= 29) builder.setMetered(false);
                tun = builder.establish();
                if (tun == null) throw new IllegalStateException("مجوز VPN داده نشده است");
                account.startSession(newSessionId(), server.id);
                core.startLoop(ConfigBuilder.build(server.config), tun.getFd());
            } catch (Exception e) {
                Log.e(TAG, "connect failed: " + e.getClass().getSimpleName());
                teardown();
                err = "کانفیگ سرور «" + server.name + "» اجرا نشد";
            }
            String failure = err;
            main.post(() -> {
                if (id != session) return;
                if (failure != null) {
                    finish(failure);
                    return;
                }
                currentServer = server.id;
                currentConfig = server.config;
                update(State.ON, NOT_TESTED, null);
                testDelay(id);
                main.postDelayed(statsTick, STATS_MS);
                main.postDelayed(recheck, RECHECK_MS);
            });
        });
    }

    /** Restarts only the core; the TUN stays up, so nothing leaks outside the tunnel. */
    private void switchTo(Account.Server server) {
        if (switching) return;
        switching = true;
        int id = session;
        currentServer = server.id;
        currentConfig = server.config;
        update(State.ON, NOT_TESTED, null);
        worker.execute(() -> {
            boolean ok = false;
            try {
                if (tun != null) {
                    countTraffic();
                    core.stopLoop();
                    // Each server has its own session so its cap is counted correctly.
                    account.startSession(newSessionId(), server.id);
                    core.startLoop(ConfigBuilder.build(server.config), tun.getFd());
                    ok = true;
                }
            } catch (Exception e) {
                Log.e(TAG, "switch failed: " + e.getClass().getSimpleName());
            }
            boolean started = ok;
            main.post(() -> {
                switching = false;
                if (id != session) return;
                if (started) {
                    testDelay(id);
                } else {
                    prober.set(server.id, Prober.FAILED);
                    currentConfig = null; // retried at the next check
                }
            });
        });
    }

    private static String newSessionId() {
        return java.util.UUID.randomUUID().toString().replace("-", "");
    }

    /** Moves away as soon as the cap of the current server is used up. */
    private void leaveFullServer() {
        for (Account.Server s : account.servers())
            if (s.id == currentServer && s.full()) reconsider();
    }

    /** Switches if another server is now the better choice, or the current one changed. */
    private void reconsider() {
        if (state != State.ON || switching) return;
        Account.Server next = chosen(currentServer);
        if (next == null) stop("سرور قابل استفاده‌ای ندارید؛ محدودیت مصرف تمام شده است");
        else if (next.id != currentServer || !next.config.equals(currentConfig)) switchTo(next);
    }

    /** Called after every sync with the site. */
    private void onSynced() {
        if (state != State.ON) return;
        String blocked = account.blocked();
        if (blocked != null) {
            stop(blocked);
            return;
        }
        boolean known = false, same = false;
        for (Account.Server s : account.usableServers()) {
            if (s.id == currentServer) {
                known = true;
                same = s.config.equals(currentConfig);
            }
        }
        if (!known || !same) reconsider();
    }

    /** Worker thread only. */
    private void countTraffic() {
        long[] n = ConfigBuilder.usage(core.queryAllOutboundTrafficStats());
        account.addTraffic(n[0], n[1]);
    }

    private void stopTimers() {
        main.removeCallbacks(statsTick);
        main.removeCallbacks(recheck);
    }

    /** HTTP round trip through the running core, i.e. through the proxy server itself. */
    private void testDelay(int id) {
        if (delayMs == TESTING) return;
        update(State.ON, TESTING, null);
        notifyText("متصل · در حال تست…");
        tester.execute(() -> {
            long result = FAILED;
            String err = null;
            for (String url : TEST_URLS) {
                try {
                    result = Math.max(1, core.measureDelay(url));
                    err = null;
                    break;
                } catch (Exception e) {
                    Log.w(TAG, "delay test failed", e);
                    err = String.valueOf(e.getMessage());
                }
            }
            long ms = result;
            String failure = err;
            main.post(() -> {
                if (id != session || state != State.ON) return;
                update(State.ON, ms, failure);
                notifyText(ms > 0 ? "متصل · " + ms + " ms" : "متصل · سرور پاسخ نداد");
            });
        });
    }

    private void disconnect() {
        stop(null);
    }

    private void stop(String reason) {
        int id = ++session;
        stopTimers();
        worker.execute(() -> {
            teardown();
            main.post(() -> { if (id == session) finish(reason); });
        });
    }

    private void finish(String err) {
        currentServer = -1;
        update(State.OFF, NOT_TESTED, err);
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf(lastStartId);
    }

    /** Worker thread only. The core works on a duplicate of the descriptor, so both are closed. */
    private void teardown() {
        boolean wasRunning = core.getIsRunning();
        if (wasRunning) countTraffic();
        try { core.stopLoop(); } catch (Exception e) { Log.w(TAG, "stop failed", e); }
        account.endSession();
        if (tun != null) {
            try { tun.close(); } catch (java.io.IOException e) { Log.w(TAG, "tun close failed", e); }
            tun = null;
        }
    }

    @Override public void onRevoke() { main.post(this::disconnect); }

    @Override public void onDestroy() {
        session++;
        stopTimers();
        account.serviceListener = null;
        account.release();
        currentServer = -1;
        worker.execute(this::teardown);
        worker.shutdown();
        tester.shutdown();
        update(State.OFF, NOT_TESTED, error);
        super.onDestroy();
    }

    private static void update(State s, long delay, String err) {
        state = s;
        delayMs = delay;
        error = err;
        if (listener != null) listener.run();
    }

    private void notifyText(String text) {
        getSystemService(NotificationManager.class).notify(1, notification(text));
    }

    private Notification notification(String text) {
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, HvpnService.class).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_shield)
                .setContentTitle("HVPN").setContentText(text).setOngoing(true).setContentIntent(open)
                .addAction(new Notification.Action.Builder(null, "قطع اتصال", stop).build()).build();
    }
}
