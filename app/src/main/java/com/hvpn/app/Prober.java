package com.hvpn.app;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import go.Seq;
import libv2ray.Libv2ray;

/** Real delay test of every server, each through its own temporary core. */
final class Prober {
    static final long FAILED = -2;
    private static final String URL = "https://www.gstatic.com/generate_204";
    private static Prober instance;

    static synchronized Prober get(Context c) {
        if (instance == null) instance = new Prober(c.getApplicationContext());
        return instance;
    }

    private final ExecutorService pool = Executors.newFixedThreadPool(4);
    private final ExecutorService runner = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Map<Integer, Long> delays = new HashMap<>();
    private final List<Runnable> waiting = new ArrayList<>();
    private boolean running;

    Runnable listener;

    private Prober(Context c) {
        Seq.setContext(c);
        Libv2ray.initCoreEnv(c.getFilesDir().getAbsolutePath(), "");
    }

    synchronized Map<Integer, Long> delays() { return new HashMap<>(delays); }
    synchronized boolean running() { return running; }
    synchronized void set(int id, long ms) { delays.put(id, ms); }

    /** Tests all servers; "done" runs on the main thread. Calls made meanwhile share the result. */
    synchronized void test(List<Account.Server> servers, Runnable done) {
        if (done != null) waiting.add(done);
        if (running) return;
        running = true;
        notifyScreen();
        runner.execute(() -> {
            List<Future<?>> jobs = new ArrayList<>();
            for (Account.Server s : servers) {
                jobs.add(pool.submit(() -> {
                    long ms = FAILED;
                    try {
                        ms = Math.max(1, Libv2ray.measureOutboundDelay(ConfigBuilder.build(s.config), URL));
                    } catch (Exception e) {
                        // The message may contain server details, so only the type is logged.
                        Log.w("HVPN", "probe " + s.id + " failed: " + e.getClass().getSimpleName());
                    }
                    set(s.id, ms);
                    notifyScreen();
                }));
            }
            for (Future<?> job : jobs) {
                try { job.get(); } catch (Exception e) { Log.w("HVPN", "probe", e); }
            }
            List<Runnable> callbacks;
            synchronized (this) {
                running = false;
                callbacks = new ArrayList<>(waiting);
                waiting.clear();
            }
            for (Runnable r : callbacks) main.post(r);
            notifyScreen();
        });
    }

    private void notifyScreen() {
        main.post(() -> { if (listener != null) listener.run(); });
    }
}
