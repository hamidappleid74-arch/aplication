package com.hvpn.app;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.net.VpnService;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

public final class MainActivity extends Activity {
    private static final int BG = 0xFF0E1614, CARD = 0xFF1A2522, TEXT = 0xFFEAF2EF, MUTED = 0xFF93A59F,
            GREEN = 0xFF2FBF8A, AMBER = 0xFFE0A63A, RED = 0xFFE8705F, OFF = 0xFF2A3834;
    private static final int REQ_VPN = 1;

    private Account account;
    private Prober prober;
    private TextView button, status, delay, quota, time;
    private LinearLayout list;
    private boolean showingLogin;
    private final android.os.Handler clock = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            renderAccount();
            clock.postDelayed(this, 1000);
        }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        account = Account.get(this);
        prober = Prober.get(this);
        if (account.signedIn()) buildHome();
        else buildLogin();
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2);
    }

    private LinearLayout page() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(20), dp(24), dp(20), dp(24));
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        TextView title = text("HVPN", 24, TEXT);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.setFillViewport(true);
        scroll.addView(root);
        setContentView(scroll);
        return root;
    }

    private void buildLogin() {
        showingLogin = true;
        LinearLayout root = page();
        EditText name = field("نام کاربری", android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        EditText pass = field("رمز عبور", android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        TextView message = text(account.configured() ? "" : "کلید عمومی سرور هنوز در برنامه قرار نگرفته است",
                14, RED);
        message.setGravity(Gravity.CENTER);
        message.setPadding(0, dp(12), 0, dp(12));
        TextView enter = action("ورود", null);
        enter.setOnClickListener(v -> {
            String n = name.getText().toString().trim(), p = pass.getText().toString();
            if (!account.configured() || n.isEmpty() || p.isEmpty()) {
                if (account.configured()) message.setText("نام کاربری و رمز را وارد کنید");
                return;
            }
            enter.setEnabled(false);
            enter.setText("در حال ورود…");
            account.login(n, p, error -> {
                if (isDestroyed()) return;
                enter.setEnabled(true);
                enter.setText("ورود");
                if (error != null) message.setText(error);
            });
        });
        LinearLayout.LayoutParams first = wide();
        first.setMargins(0, dp(48), 0, dp(8));
        root.addView(name, first);
        root.addView(pass, wide());
        root.addView(message, wide());
        root.addView(enter, wide());
    }

    private EditText field(String hint, int type) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setInputType(type);
        e.setTextColor(TEXT);
        e.setHintTextColor(MUTED);
        e.setGravity(Gravity.CENTER);
        e.setMinHeight(dp(52));
        return e;
    }

    private void buildHome() {
        showingLogin = false;
        LinearLayout root = page();
        quota = text("", 17, TEXT);
        time = text("", 15, MUTED);
        for (TextView v : new TextView[]{quota, time}) {
            v.setGravity(Gravity.CENTER);
            v.setPadding(0, dp(6), 0, 0);
            root.addView(v, wide());
        }

        button = text("", 22, TEXT);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setGravity(Gravity.CENTER);
        button.setOnClickListener(v -> toggle());
        LinearLayout.LayoutParams big = new LinearLayout.LayoutParams(dp(180), dp(180));
        big.setMargins(0, dp(28), 0, dp(20));
        root.addView(button, big);

        status = text("", 16, MUTED);
        status.setGravity(Gravity.CENTER);
        root.addView(status);

        delay = text("", 20, TEXT);
        delay.setGravity(Gravity.CENTER);
        delay.setMinHeight(dp(48));
        delay.setPadding(dp(16), dp(8), dp(16), dp(8));
        delay.setOnClickListener(v -> {
            if (HvpnService.state == HvpnService.State.ON) send(HvpnService.ACTION_TEST);
        });
        root.addView(delay);

        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams below = wide();
        below.setMargins(0, dp(16), 0, dp(12));
        root.addView(list, below);

        LinearLayout actions = new LinearLayout(this);
        actions.addView(action("تست دوبارهٔ سرورها", v -> prober.test(account.servers(), null)), weight());
        actions.addView(action("خروج از حساب", v -> logout()), weight());
        root.addView(actions, wide());
    }

    private void logout() {
        if (HvpnService.state != HvpnService.State.OFF) {
            toast("اول اتصال را قطع کنید");
            return;
        }
        account.logout();
    }

    @Override protected void onStart() {
        super.onStart();
        HvpnService.listener = () -> { render(); renderList(); };
        prober.listener = this::renderList;
        account.screenListener = this::onAccount;
        account.hold();
        onAccount();
        // Test right away when the app is opened.
        if (account.signedIn()) prober.test(account.servers(), null);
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

    private String testedIds = "";

    private void onAccount() {
        if (account.signedIn() == showingLogin) {
            testedIds = "";
            if (showingLogin) buildHome();
            else buildLogin();
        }
        if (showingLogin) return;
        // New or changed servers are tested as soon as they arrive.
        StringBuilder ids = new StringBuilder();
        for (Account.Server s : account.servers()) ids.append(s.id).append(':').append(s.config.hashCode()).append(',');
        if (!ids.toString().equals(testedIds) && !prober.running()) {
            testedIds = ids.toString();
            prober.test(account.servers(), null);
        }
        render();
        renderAccount();
        renderList();
    }

    private void renderAccount() {
        if (showingLogin) return;
        quota.setText(account.username() + " · باقی‌مانده " + size(account.remaining())
                + " از " + size(account.quota()));
        long left = account.secondsLeft();
        String t = left < 0 ? account.days() + " روز؛ با اولین مصرف شروع می‌شود"
                : String.format(java.util.Locale.US, "\u2066%d\u2069 روز و \u2066%02d:%02d:%02d\u2069 مانده",
                        left / 86400, left % 86400 / 3600, left % 3600 / 60, left % 60);
        String blocked = account.blocked();
        time.setText(blocked != null ? blocked : account.online() ? t : t + "\nارتباط با سایت قطع است");
        time.setTextColor(blocked != null ? RED : MUTED);
    }

    private static String size(long bytes) {
        double gb = bytes / 1073741824.0;
        return gb >= 1 ? String.format(java.util.Locale.US, "\u2066%.2f\u2069 گیگ", gb)
                : String.format(java.util.Locale.US, "\u2066%.1f\u2069 مگ", bytes / 1048576.0);
    }

    private void toggle() {
        if (HvpnService.state != HvpnService.State.OFF) {
            send(HvpnService.ACTION_STOP);
            return;
        }
        String blocked = account.blocked();
        if (blocked != null || account.servers().isEmpty()) {
            toast(blocked != null ? blocked : "هنوز سروری دریافت نشده است");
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
        else toast("بدون مجوز VPN اتصال ممکن نیست");
    }

    private void startVpn() {
        startForegroundService(new Intent(this, HvpnService.class).setAction(HvpnService.ACTION_CONNECT));
    }

    private void send(String action) {
        startService(new Intent(this, HvpnService.class).setAction(action));
    }

    private void render() {
        if (showingLogin) return;
        HvpnService.State s = HvpnService.state;
        boolean on = s == HvpnService.State.ON, busy = s == HvpnService.State.CONNECTING;
        button.setText(on ? "قطع اتصال" : busy ? "لغو" : "اتصال");
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(on ? 0xFF17614A : OFF);
        circle.setStroke(dp(5), on ? GREEN : busy ? AMBER : MUTED);
        button.setBackground(ripple(circle));

        String err = HvpnService.error;
        status.setText(on ? "متصل" : busy ? "در حال اتصال…" : err != null ? "اتصال برقرار نشد\n" + err : "قطع");
        status.setTextColor(on ? GREEN : busy ? AMBER : err != null ? RED : MUTED);

        long ms = HvpnService.delayMs;
        if (!on) {
            delay.setText("");
        } else if (ms == HvpnService.TESTING) {
            delay.setText("در حال تست Real Delay…");
            delay.setTextColor(MUTED);
        } else if (ms > 0) {
            delay.setText("Real Delay: \u2066" + ms + " ms\u2069");
            delay.setTextColor(ms < 800 ? GREEN : ms < 2000 ? AMBER : RED);
        } else if (ms == HvpnService.FAILED) {
            delay.setText("سرور پاسخ نداد؛ برای تست دوباره بزنید");
            delay.setTextColor(RED);
        }
    }

    private void renderList() {
        if (showingLogin) return;
        list.removeAllViews();
        List<Account.Server> servers = account.servers();
        java.util.Map<Integer, Long> delays = prober.delays();
        if (servers.isEmpty()) {
            TextView empty = text("هنوز سروری برای شما ثبت نشده است", 14, MUTED);
            empty.setGravity(Gravity.CENTER);
            list.addView(empty);
            return;
        }
        list.addView(text(account.pinned() == -1 ? "انتخاب سرور: خودکار"
                : "انتخاب دستی؛ برای خودکار، دوباره روی همان سرور بزنید", 13, MUTED));
        for (Account.Server s : servers) {
            boolean active = s.id == HvpnService.currentServer, pinned = s.id == account.pinned();
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(dp(56));
            row.setPadding(dp(16), 0, dp(16), 0);
            row.setBackground(ripple(card(active ? GREEN : pinned ? AMBER : CARD)));
            row.setOnClickListener(v -> select(s.id));
            row.addView(text(s.name, 15, TEXT), weight());
            Long ms = delays.get(s.id);
            row.addView(text(ms == null ? "…" : ms > 0 ? "\u2066" + ms + " ms\u2069" : "ناموفق",
                    13, ms != null && ms > 0 ? GREEN : MUTED));
            LinearLayout.LayoutParams p = wide();
            p.setMargins(0, dp(4), 0, dp(4));
            list.addView(row, p);
        }
    }

    private void select(int id) {
        account.pin(account.pinned() == id ? -1 : id);
        renderList();
        // Apply to a running connection right away.
        if (HvpnService.state != HvpnService.State.OFF) startVpn();
    }

    private TextView text(String s, int sp, int color) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextSize(sp);
        v.setTextColor(color);
        return v;
    }

    private TextView action(String label, View.OnClickListener l) {
        TextView v = text(label, 14, TEXT);
        v.setGravity(Gravity.CENTER);
        v.setMinHeight(dp(50));
        v.setBackground(ripple(card(CARD)));
        v.setOnClickListener(l);
        return v;
    }

    private GradientDrawable card(int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(CARD);
        d.setCornerRadius(dp(12));
        d.setStroke(dp(2), stroke);
        return d;
    }

    private static Drawable ripple(Drawable d) {
        return new RippleDrawable(ColorStateList.valueOf(Color.argb(50, 255, 255, 255)), d, null);
    }

    private LinearLayout.LayoutParams wide() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams weight() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        p.setMargins(dp(4), 0, dp(4), 0);
        return p;
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }
}
