package com.hvpn.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.VpnService;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;

public final class MainActivity extends Activity {
    private static final int REQ_VPN = 1;

    private Account account;
    private Prober prober;
    private AuthScreen auth;
    private Shop shop;
    private Home home;
    private Net net;
    private boolean showingLogin;
    private String testedIds = "";

    private final Handler clock = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!showingLogin) home.updateAccount();
            clock.postDelayed(this, 1000);
        }
    };

    private final Home.Actions actions = new Home.Actions() {
        @Override public void toggle() { MainActivity.this.toggle(); }
        @Override public void buy() { shop.buy(); }
        @Override public void readNews(Account.News n) { showNews(n); }
        @Override public void testDelay() {
            if (HvpnService.state == HvpnService.State.ON) send(HvpnService.ACTION_TEST);
        }
        @Override public void testServers() { prober.test(account.usableServers(), null); }
        @Override public void select(int id) { pin(id); }
        @Override public void auto(boolean on) {
            if (on) {
                pin(-1);
                return;
            }
            // Manual mode starts with the server in use, or the first one.
            int id = HvpnService.currentServer;
            if (id == -1 && !account.usableServers().isEmpty()) id = account.usableServers().get(0).id;
            pin(id);
        }
        @Override public void logout() { MainActivity.this.logout(); }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        account = Account.get(this);
        prober = Prober.get(this);
        shop = new Shop(this);
        auth = new AuthScreen(this, account, shop);
        net = new Net(this);
        if (account.signedIn()) open();
        else showLogin();
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2);
    }

    private void showLogin() {
        showingLogin = true;
        testedIds = "";
        auth.login();
    }

    /** The single signed-in screen. */
    private void open() {
        showingLogin = false;
        home = new Home(this, account, prober, actions);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setGravity(Gravity.CENTER_HORIZONTAL);
        body.setPadding(dp(18), dp(14), dp(18), dp(14));
        home.build(body);
        if (home.fixed()) {
            Screens.show(this, body);
        } else {
            ScrollView scroll = new ScrollView(this);
            scroll.setFillViewport(true);
            scroll.addView(body);
            Screens.show(this, scroll);
        }
        home.online(net.up());
        refresh();
    }

    private void refresh() {
        home.updateAccount();
        home.updateState();
        home.updateServers();
    }

    /** Losing or regaining the internet is announced at once. */
    private void onNetwork() {
        boolean up = net.up();
        if (showingLogin) auth.online(up);
        else {
            home.online(up);
            home.updateAccount();
        }
        if (up != wasOnline) {
            wasOnline = up;
            Screens.toast(this, up ? "اینترنت وصل شد" : Net.MESSAGE);
            if (up && account.signedIn()) account.refresh(false);
        }
    }

    private boolean wasOnline = true;

    @Override protected void onStart() {
        super.onStart();
        HvpnService.listener = () -> {
            if (showingLogin) return;
            home.updateState();
            home.updateServers();
        };
        prober.listener = () -> { if (!showingLogin) home.updateServers(); };
        account.screenListener = this::onAccount;
        account.hold();
        onAccount();
        net.watch(this::onNetwork);
        onNetwork();
        // Test right away when the app is opened.
        if (account.signedIn()) prober.test(account.usableServers(), null);
        // Back from the shop: confirm any payment.
        if (shop.awaitingPayment) {
            shop.awaitingPayment = false;
            if (account.signedIn()) account.refresh(true);
        }
        clock.post(tick);
        Update.check(this);
    }

    @Override protected void onStop() {
        HvpnService.listener = null;
        prober.listener = null;
        account.screenListener = null;
        net.stop();
        account.release();
        clock.removeCallbacks(tick);
        super.onStop();
    }

    private void onAccount() {
        if (!account.signedIn()) {
            if (!showingLogin) showLogin();
            return;
        }
        if (showingLogin) open();
        // New or changed servers are tested as soon as they arrive.
        StringBuilder ids = new StringBuilder();
        for (Account.Server s : account.usableServers()) ids.append(s.id).append(':').append(s.config.hashCode()).append(',');
        if (!ids.toString().equals(testedIds) && !prober.running()) {
            testedIds = ids.toString();
            prober.test(account.usableServers(), null);
        }
        refresh();
        popupNews();
    }

    /** A new announcement is also shown once in a window as soon as it arrives. */
    private void popupNews() {
        java.util.List<Account.News> unread = account.unreadNews();
        if (unread.isEmpty() || unread.get(0).id <= shownNews || isFinishing()) return;
        shownNews = unread.get(0).id;
        showNews(unread.get(0));
    }

    private int shownNews;

    private void showNews(Account.News n) {
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Light_Dialog_Alert)
                .setTitle(n.title).setMessage(n.body)
                .setPositiveButton("متوجه شدم", (d, w) -> {
                    account.markNewsSeen();
                    if (!showingLogin) refresh();
                })
                .setNegativeButton("بعداً", null)
                .show();
    }

    private void pin(int id) {
        account.pin(id);
        home.updateServers();
        // Apply to a running connection right away.
        if (HvpnService.state != HvpnService.State.OFF) startVpn();
    }

    private void logout() {
        if (HvpnService.state != HvpnService.State.OFF) {
            Screens.toast(this, "اول اتصال را قطع کنید");
            return;
        }
        account.logout();
    }

    private void toggle() {
        if (HvpnService.state != HvpnService.State.OFF) {
            send(HvpnService.ACTION_STOP);
            return;
        }
        String blocked = account.blocked();
        if (blocked != null || account.usableServers().isEmpty()) {
            Screens.toast(this, blocked != null ? blocked : account.servers().isEmpty() ? "هنوز سروری دریافت نشده است"
                    : "محدودیت مصرف سرورهای شما تمام شده است");
            return;
        }
        Intent permission = VpnService.prepare(this);
        if (permission == null) startVpn();
        else startActivityForResult(permission, REQ_VPN);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != REQ_VPN) return;
        if (result == RESULT_OK) startVpn();
        else Screens.toast(this, "بدون مجوز VPN اتصال ممکن نیست");
    }

    private void startVpn() {
        startForegroundService(new Intent(this, HvpnService.class).setAction(HvpnService.ACTION_CONNECT));
    }

    private void send(String action) {
        startService(new Intent(this, HvpnService.class).setAction(action));
    }

    private int dp(int v) { return Ui.dp(this, v); }
}
