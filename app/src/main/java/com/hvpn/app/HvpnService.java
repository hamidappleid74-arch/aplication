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

    @Override public void onCreate() {
        super.onCreate();
        Seq.setContext(getApplicationContext());
        Libv2ray.initCoreEnv(getFilesDir().getAbsolutePath(), "");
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
        // Explicit connect, or a start by Android's always-on VPN.
        connect();
        return START_NOT_STICKY;
    }

    private void connect() {
        int id = ++session;
        update(State.CONNECTING, NOT_TESTED, null);
        if (Build.VERSION.SDK_INT >= 34)
            startForeground(1, notification("در حال اتصال…"), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else
            startForeground(1, notification("در حال اتصال…"));
        ConfigBuilder.Item item = new Store(this).selected();
        worker.execute(() -> {
            String err = null;
            try {
                teardown();
                if (item == null) throw new IllegalStateException("کانفیگی انتخاب نشده است");
                String config = ConfigBuilder.build(item.raw);
                Builder builder = new Builder().setSession("HVPN").setMtu(1500)
                        .addAddress("172.19.0.1", 30).addRoute("0.0.0.0", 0).addDnsServer("1.1.1.1")
                        // Keeps Xray's own connection to the server out of the TUN.
                        .addDisallowedApplication(getPackageName());
                if (Build.VERSION.SDK_INT >= 29) builder.setMetered(false);
                tun = builder.establish();
                if (tun == null) throw new IllegalStateException("مجوز VPN داده نشده است");
                core.startLoop(config, tun.getFd());
            } catch (Exception e) {
                Log.e(TAG, "connect failed", e);
                teardown();
                err = String.valueOf(e.getMessage());
            }
            String failure = err;
            main.post(() -> {
                if (id != session) return;
                if (failure != null) {
                    finish(failure);
                    return;
                }
                update(State.ON, NOT_TESTED, null);
                testDelay(id);
            });
        });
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
        int id = ++session;
        worker.execute(() -> {
            teardown();
            main.post(() -> { if (id == session) finish(null); });
        });
    }

    private void finish(String err) {
        update(State.OFF, NOT_TESTED, err);
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf(lastStartId);
    }

    /** Worker thread only. The core works on a duplicate of the descriptor, so both are closed. */
    private void teardown() {
        try { core.stopLoop(); } catch (Exception e) { Log.w(TAG, "stop failed", e); }
        if (tun != null) {
            try { tun.close(); } catch (java.io.IOException e) { Log.w(TAG, "tun close failed", e); }
            tun = null;
        }
    }

    @Override public void onRevoke() { main.post(this::disconnect); }

    @Override public void onDestroy() {
        session++;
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
