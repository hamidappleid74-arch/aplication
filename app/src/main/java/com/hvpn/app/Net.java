package com.hvpn.app;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.os.Handler;
import android.os.Looper;
import android.widget.TextView;

/** Tells whether the phone has internet at all; the VPN itself does not count. */
final class Net {
    private final ConnectivityManager cm;
    private final Handler main = new Handler(Looper.getMainLooper());
    private ConnectivityManager.NetworkCallback callback;

    Net(Context c) { cm = c.getSystemService(ConnectivityManager.class); }

    boolean up() {
        for (Network n : cm.getAllNetworks()) {
            NetworkCapabilities c = cm.getNetworkCapabilities(n);
            if (c != null && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    && !c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return true;
        }
        return false;
    }

    void watch(Runnable changed) {
        // The default request leaves VPN networks out.
        callback = new ConnectivityManager.NetworkCallback() {
            // Read a moment later, when the system list is up to date.
            @Override public void onAvailable(Network n) { main.postDelayed(changed, 300); }
            @Override public void onLost(Network n) { main.postDelayed(changed, 300); }
        };
        cm.registerNetworkCallback(new NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(), callback);
    }

    void stop() {
        if (callback != null) cm.unregisterNetworkCallback(callback);
        callback = null;
    }

    static final String MESSAGE = "اینترنت شما قطع است؛ وای‌فای یا دادهٔ همراه را بررسی کنید";

    /** Red notice strip, hidden while there is internet. */
    static TextView banner(Context c) {
        TextView v = Ui.text(c, MESSAGE, 12.5f, Ui.RED, Ui.W_BOLD);
        v.setGravity(android.view.Gravity.CENTER);
        v.setPadding(Ui.dp(c, 12), Ui.dp(c, 10), Ui.dp(c, 12), Ui.dp(c, 10));
        v.setBackground(Ui.box(c, 16, Ui.SOFT_RED, 0x55E5484D, 1));
        v.setVisibility(android.view.View.GONE);
        return v;
    }
}
