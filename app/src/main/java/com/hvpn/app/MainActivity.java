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
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;

public final class MainActivity extends Activity {
    static final int HOME = 0, REPORTS = 1, SERVERS = 2, PROFILE = 3, NEWS = 4, WALLET = 5;
    private static final int REQ_VPN = 1;

    private Account account;
    private Prober prober;
    private AuthScreen auth;
    private Pages pages;
    private Home home;
    private Runnable pageRefresh;
    private int tab = HOME, shownNews;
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
        @Override public void open(int t) { MainActivity.this.open(t); }
        @Override public void testDelay() {
            if (HvpnService.state == HvpnService.State.ON) send(HvpnService.ACTION_TEST);
        }
        @Override public void testServers() { prober.test(account.servers(), null); }
        @Override public void select(int id) { pin(id); }
        @Override public void auto(boolean on) {
            if (on) {
                pin(-1);
                return;
            }
            // Manual mode starts with the server in use, or the first one.
            int id = HvpnService.currentServer;
            if (id == -1 && !account.servers().isEmpty()) id = account.servers().get(0).id;
            pin(id);
        }
        @Override public void logout() { MainActivity.this.logout(); }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        account = Account.get(this);
        prober = Prober.get(this);
        auth = new AuthScreen(this, account);
        pages = new Pages(this, account);
        if (b != null) tab = b.getInt("tab", HOME);
        if (account.signedIn()) open(tab);
        else showLogin();
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2);
    }

    @Override protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putInt("tab", tab);
    }

    private void showLogin() {
        showingLogin = true;
        tab = HOME;
        testedIds = "";
        auth.login();
    }

    /** Builds one of the signed-in screens with the bottom bar. */
    private void open(int next) {
        showingLogin = false;
        tab = next;
        home = new Home(this, account, prober, actions);
        pageRefresh = null;

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setGravity(Gravity.CENTER_HORIZONTAL);
        body.setPadding(dp(16), dp(16), dp(16), dp(16));
        if (next == HOME) home.build(body);
        else if (next == SERVERS) home.servers(body);
        else if (next == WALLET) pageRefresh = pages.wallet(body);
        else if (next == REPORTS) pageRefresh = pages.reports(body);
        else if (next == NEWS) pageRefresh = pages.news(body);
        else pageRefresh = pages.profile(body, () -> open(WALLET), () -> open(REPORTS),
                () -> open(NEWS), this::logout);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(body);
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        column.addView(navigation(), new LinearLayout.LayoutParams(-1, dp(64)));
        Screens.show(this, column);
        refresh();
    }

    private LinearLayout navigation() {
        LinearLayout bar = new LinearLayout(this);
        bar.setBackgroundColor(Ui.NAV);
        int[][] items = {{HOME, IconView.HOME}, {REPORTS, IconView.CHART},
                {SERVERS, IconView.SERVERS}, {PROFILE, IconView.PROFILE}};
        for (int[] item : items) {
            boolean selected = item[0] == tab;
            FrameLayout cell = new FrameLayout(this);
            cell.addView(Ui.icon(this, item[1], 26, selected ? Ui.WHITE : Ui.DIM),
                    new FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER));
            if (selected) {
                android.view.View mark = new android.view.View(this);
                mark.setBackgroundColor(Ui.CYAN);
                cell.addView(mark, new FrameLayout.LayoutParams(dp(44), dp(2), Gravity.TOP | Gravity.CENTER_HORIZONTAL));
            }
            Ui.click(cell, () -> open(item[0]));
            bar.addView(cell, new LinearLayout.LayoutParams(0, -1, 1));
        }
        return bar;
    }

    private void refresh() {
        home.updateAccount();
        home.updateState();
        home.updateServers();
        if (pageRefresh != null) pageRefresh.run();
    }

    @Override public void onBackPressed() {
        if (showingLogin) {
            if (!auth.back()) super.onBackPressed();
        } else if (tab != HOME) {
            open(HOME);
        } else {
            super.onBackPressed();
        }
    }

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
        // Test right away when the app is opened.
        if (account.signedIn()) prober.test(account.servers(), null);
        // Back from the payment gateway: confirm it and update the wallet.
        if (pages.awaitingPayment && account.signedIn()) {
            pages.awaitingPayment = false;
            account.reports(error -> {
                if (error != null) Screens.toast(this, error);
                account.refresh();
            });
        }
        clock.post(tick);
    }

    @Override protected void onStop() {
        HvpnService.listener = null;
        prober.listener = null;
        account.screenListener = null;
        account.release();
        clock.removeCallbacks(tick);
        super.onStop();
    }

    private void onAccount() {
        if (!account.signedIn()) {
            if (!showingLogin) showLogin();
            return;
        }
        if (showingLogin) open(HOME);
        // New or changed servers are tested as soon as they arrive.
        StringBuilder ids = new StringBuilder();
        for (Account.Server s : account.servers()) ids.append(s.id).append(':').append(s.config.hashCode()).append(',');
        if (!ids.toString().equals(testedIds) && !prober.running()) {
            testedIds = ids.toString();
            prober.test(account.servers(), null);
        }
        refresh();
        popupNews();
    }

    /** A new announcement is shown once as soon as it arrives. */
    private void popupNews() {
        java.util.List<Account.News> unread = account.unreadNews();
        if (unread.isEmpty() || unread.get(0).id <= shownNews || isFinishing()) return;
        Account.News n = unread.get(0);
        shownNews = n.id;
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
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
        if (blocked != null || account.servers().isEmpty()) {
            Screens.toast(this, blocked != null ? blocked : "هنوز سروری دریافت نشده است");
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
