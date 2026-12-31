package com.hvpn.app;

import android.app.Activity;
import android.text.InputType;
import android.text.method.PasswordTransformationMethod;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Login. Recovery and buying open pages of the site. */
final class AuthScreen {
    private final Activity a;
    private final Account account;

    AuthScreen(Activity a, Account account, Shop shop) {
        this.a = a;
        this.account = account;
        this.shop = shop;
    }

    private int dp(int v) { return Ui.dp(a, v); }

    private TextView offline;
    private final Shop shop;

    void online(boolean up) {
        if (offline != null) offline.setVisibility(up ? View.GONE : View.VISIBLE);
    }

    private LinearLayout page() {
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(24), dp(24), dp(24), dp(24));
        ScrollView scroll = new ScrollView(a);
        scroll.setFillViewport(true);
        scroll.addView(root);
        Screens.show(a, scroll);
        offline = Net.banner(a);
        root.addView(offline, Ui.wide());
        offline.setVisibility(new Net(a).up() ? View.GONE : View.VISIBLE);
        root.addView(new LogoView(a), Screens.margins(new LinearLayout.LayoutParams(dp(130), dp(130)), a, 0, 28, 0, 0));
        return root;
    }

    private void heading(LinearLayout root, String title, String sub) {
        TextView t = Ui.text(a, title, 21, Ui.TEXT, Ui.W_BOLD);
        t.setGravity(Gravity.CENTER);
        root.addView(t, Screens.margins(Ui.wide(), a, 0, 18, 0, 10));
        TextView m = Ui.text(a, sub, 13.5f, Ui.MUTED);
        m.setGravity(Gravity.CENTER);
        root.addView(m, Screens.margins(Ui.wide(), a, 0, 0, 0, 30));
    }

    private EditText field(LinearLayout card, int icon, String hint, int type, boolean secret) {
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), 0, dp(14), 0);
        row.setBackground(Ui.box(a, 16, Ui.CARD, Ui.STROKE, 1));
        Ui.shadow(a, row);
        row.addView(Ui.icon(a, icon, 22, Ui.MUTED));
        EditText e = Screens.input(a, hint, type);
        if (secret) e.setTransformationMethod(PasswordTransformationMethod.getInstance());
        row.addView(e, new LinearLayout.LayoutParams(0, dp(58), 1));
        if (secret) {
            IconView eye = Ui.icon(a, IconView.EYE, 22, Ui.DIM);
            Ui.click(eye, () -> {
                boolean hidden = e.getTransformationMethod() != null;
                e.setTransformationMethod(hidden ? null : PasswordTransformationMethod.getInstance());
                eye.setTint(hidden ? Ui.ACCENT : Ui.DIM);
                e.setSelection(e.length());
            });
            row.addView(eye);
        }
        e.setOnFocusChangeListener((v, focus) ->
                row.setBackground(Ui.box(a, 16, Ui.CARD, focus ? Ui.ACCENT : Ui.STROKE, 1)));
        card.addView(row, Screens.margins(Ui.wide(), a, 0, 0, 0, 14));
        return e;
    }

    private TextView message(LinearLayout card) {
        TextView m = Ui.text(a, "", 12.5f, Ui.RED);
        m.setGravity(Gravity.CENTER);
        card.addView(m, Screens.margins(Ui.wide(), a, 0, 4, 0, 10));
        return m;
    }

    void login() {
        LinearLayout root = page();
        heading(root, "به HVPN خوش آمدید", "برای اتصال، وارد حساب خود شوید");
        EditText name = field(root, IconView.PROFILE, "شماره موبایل", InputType.TYPE_CLASS_PHONE, false);
        EditText pass = field(root, IconView.LOCK, "رمز عبور",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD, true);
        TextView forgot = Ui.text(a, "رمز عبور را فراموش کرده‌اید؟", 12.5f, Ui.TEXT);
        forgot.setPadding(0, 0, 0, dp(8));
        Ui.click(forgot, shop::recover);
        root.addView(forgot, Ui.wrap());
        TextView message = message(root);
        String notice = account.takeNotice();
        if (notice != null) message.setText(notice);
        if (!account.configured()) message.setText("کلید عمومی سرور هنوز در برنامه قرار نگرفته است");

        FrameLayout enter = new FrameLayout(a);
        enter.setBackground(Ui.rippleOf(Ui.grad(a, 16, Ui.ACCENT, Ui.VIOLET, false)));
        Ui.shadow(a, enter);
        TextView label = Ui.text(a, "ورود به حساب", 15.5f, Ui.WHITE, Ui.W_BOLD);
        enter.addView(label, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        FrameLayout.LayoutParams arrow = new FrameLayout.LayoutParams(dp(22), dp(22),
                Gravity.CENTER_VERTICAL | Gravity.LEFT);
        arrow.leftMargin = dp(18);
        IconView chevron = Ui.icon(a, IconView.CHEVRON, 22, Ui.WHITE);
        chevron.setScaleX(-1);
        enter.addView(chevron, arrow);
        Ui.click(enter, () -> submit(name.getText().toString().trim(), pass.getText().toString(), enter, label, message));
        root.addView(enter, new LinearLayout.LayoutParams(-1, dp(58)));

        TextView buy = Ui.text(a, "خرید و تمدید اشتراک  👑", 16, Ui.VIOLET, Ui.W_BOLD);
        buy.setGravity(Gravity.CENTER);
        buy.setPadding(dp(28), 0, dp(28), 0);
        buy.setBackground(Ui.rippleOf(Ui.box(a, 26, 0x0F8B3DFF, Ui.VIOLET, 1.5f)));
        Ui.click(buy, shop::buy);
        root.addView(buy, Screens.margins(new LinearLayout.LayoutParams(-2, dp(50)), a, 0, 14, 0, 0));
    }

    private void submit(String name, String password, View button, TextView label, TextView message) {
        if (!account.configured()) return;
        String user = Screens.latin(name);
        if (user.isEmpty() || password.isEmpty()) {
            message.setText("نام کاربری و رمز را وارد کنید");
            return;
        }
        if (!new Net(a).up()) {
            message.setText(Net.MESSAGE);
            return;
        }
        button.setEnabled(false);
        label.setText("در حال ورود…");
        account.login(user, password, error -> {
            if (error == null) return;
            button.setEnabled(true);
            label.setText("ورود به حساب");
            message.setText(error);
        });
    }
}
