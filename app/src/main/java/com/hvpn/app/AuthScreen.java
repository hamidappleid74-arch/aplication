package com.hvpn.app;

import android.app.Activity;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Build;
import android.os.CancellationSignal;
import android.text.InputType;
import android.text.method.PasswordTransformationMethod;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Login, fingerprint login and password recovery by SMS. */
final class AuthScreen {
    private final Activity a;
    private final Account account;
    private final Vault vault;
    private boolean recovering;

    AuthScreen(Activity a, Account account) {
        this.a = a;
        this.account = account;
        this.vault = new Vault(a);
    }

    boolean back() {
        if (!recovering) return false;
        login();
        return true;
    }

    private int dp(int v) { return Ui.dp(a, v); }

    private LinearLayout page() {
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(24), dp(36), dp(24), dp(24));
        ScrollView scroll = new ScrollView(a);
        scroll.setFillViewport(true);
        scroll.addView(root);
        Screens.show(a, scroll);

        root.addView(new LogoView(a), new LinearLayout.LayoutParams(dp(120), dp(120)));
        TextView title = Ui.text(a, "HVPN", 40, Ui.CYAN, Ui.W_BOLD);
        title.setGravity(Gravity.CENTER);
        Ui.gradientText(title, Ui.GREEN, Ui.CYAN);
        root.addView(title, Screens.margins(Ui.wrap(), a, 0, 8, 0, 6));
        root.addView(Ui.text(a, "اتصال امن و پرسرعت", 15, Ui.MUTED));
        return root;
    }

    private LinearLayout card(LinearLayout root, String title) {
        LinearLayout card = Ui.card(a, 20);
        TextView t = Ui.text(a, title, 17, Ui.TEXT, Ui.W_BOLD);
        t.setGravity(Gravity.CENTER);
        card.addView(t, Screens.margins(Ui.wide(), a, 0, 2, 0, 14));
        root.addView(card, Screens.margins(Ui.wide(), a, 0, 28, 0, 0));
        return card;
    }

    private EditText field(LinearLayout card, int icon, String hint, int type, boolean secret) {
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), 0, dp(14), 0);
        row.setBackground(Ui.box(a, 14, Ui.FIELD, Ui.STROKE, 1));
        row.addView(Ui.icon(a, icon, 20, Ui.MUTED));
        EditText e = Screens.input(a, hint, type);
        if (secret) e.setTransformationMethod(PasswordTransformationMethod.getInstance());
        row.addView(e, new LinearLayout.LayoutParams(0, dp(54), 1));
        if (secret) {
            IconView eye = Ui.icon(a, IconView.EYE, 22, Ui.DIM);
            Ui.click(eye, () -> {
                boolean hidden = e.getTransformationMethod() != null;
                e.setTransformationMethod(hidden ? null : PasswordTransformationMethod.getInstance());
                eye.setTint(hidden ? Ui.CYAN : Ui.DIM);
                e.setSelection(e.length());
            });
            row.addView(eye);
        }
        e.setOnFocusChangeListener((v, focus) ->
                row.setBackground(Ui.box(a, 14, Ui.FIELD, focus ? Ui.CYAN : Ui.STROKE, 1)));
        card.addView(row, Screens.margins(Ui.wide(), a, 0, 0, 0, 12));
        return e;
    }

    private TextView message(LinearLayout card) {
        TextView m = Ui.text(a, "", 12.5f, Ui.RED);
        m.setGravity(Gravity.CENTER);
        card.addView(m, Screens.margins(Ui.wide(), a, 0, 0, 0, 10));
        return m;
    }

    void login() {
        recovering = false;
        LinearLayout root = page();
        LinearLayout card = card(root, "ورود به حساب کاربری");
        EditText name = field(card, IconView.PROFILE, "نام کاربری (شماره موبایل)", InputType.TYPE_CLASS_PHONE, false);
        name.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        EditText pass = field(card, IconView.LOCK, "رمز عبور",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD, true);
        TextView forgot = Ui.text(a, "فراموشی رمز عبور؟", 12.5f, Ui.MUTED);
        forgot.setPadding(0, dp(4), 0, dp(8));
        Ui.click(forgot, () -> recover(name.getText().toString().trim()));
        card.addView(forgot, Ui.wrap());
        TextView message = message(card);
        String notice = account.takeNotice();
        if (notice != null) message.setText(notice);
        if (!account.configured()) message.setText("کلید عمومی سرور هنوز در برنامه قرار نگرفته است");

        TextView enter = Screens.primary(a, "ورود به حساب");
        Ui.click(enter, () -> submit(name.getText().toString().trim(), pass.getText().toString(), enter, message));
        card.addView(enter, Ui.wide());

        if (Build.VERSION.SDK_INT >= 28) {
            LinearLayout finger = new LinearLayout(a);
            finger.setGravity(Gravity.CENTER);
            finger.setBackground(Ui.rippleOf(Ui.box(a, 18, Ui.CARD, Ui.STROKE, 1)));
            finger.addView(Ui.icon(a, IconView.FINGER, 36, Ui.CYAN));
            Ui.click(finger, () -> fingerprint(enter, message));
            root.addView(finger, Screens.margins(new LinearLayout.LayoutParams(dp(68), dp(68)), a, 0, 22, 0, 0));
        }
        TextView register = Ui.text(a, "حساب کاربری ندارید؟ ثبت نام", 13, Ui.MUTED);
        Ui.click(register, () -> Screens.toast(a, "برای ساخت حساب با پشتیبانی تماس بگیرید"));
        root.addView(register, Screens.margins(Ui.wrap(), a, 0, 18, 0, 0));
    }

    private void submit(String name, String password, TextView button, TextView message) {
        if (!account.configured()) return;
        String user = Screens.latin(name);
        if (user.isEmpty() || password.isEmpty()) {
            message.setText("نام کاربری و رمز را وارد کنید");
            return;
        }
        button.setEnabled(false);
        button.setText("در حال ورود…");
        account.login(user, password, error -> {
            if (error == null) {
                // Kept encrypted on the phone only, so the next login can use the fingerprint.
                vault.put("bio_user", user);
                vault.put("bio_pass", password);
                return;
            }
            button.setEnabled(true);
            button.setText("ورود به حساب");
            message.setText(error);
        });
    }

    private void fingerprint(TextView button, TextView message) {
        String user = vault.get("bio_user"), pass = vault.get("bio_pass");
        if (user == null || pass == null) {
            message.setText("یک بار با رمز وارد شوید تا ورود با اثر انگشت فعال شود");
            return;
        }
        if (Build.VERSION.SDK_INT < 28) return;
        new BiometricPrompt.Builder(a).setTitle("ورود به HVPN")
                .setNegativeButton("انصراف", a.getMainExecutor(), (d, w) -> { })
                .build()
                .authenticate(new CancellationSignal(), a.getMainExecutor(), new BiometricPrompt.AuthenticationCallback() {
                    @Override public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                        submit(user, pass, button, message);
                    }

                    @Override public void onAuthenticationError(int code, CharSequence text) {
                        message.setText(text);
                    }
                });
    }

    /** Step 1: ask for the mobile number and send the code. */
    private void recover(String typed) {
        recovering = true;
        LinearLayout card = card(page(), "بازیابی رمز عبور");
        EditText name = field(card, IconView.PHONE, "شماره موبایل", InputType.TYPE_CLASS_PHONE, false);
        name.setText(typed);
        TextView message = message(card);
        TextView send = Screens.primary(a, "ارسال کد");
        Ui.click(send, () -> {
            String user = Screens.latin(name.getText().toString().trim());
            if (!user.matches("09\\d{9}")) {
                message.setText("شمارهٔ موبایل را درست وارد کنید");
                return;
            }
            send.setEnabled(false);
            account.forgot(user, error -> {
                send.setEnabled(true);
                if (error != null) message.setText(error);
                else newPassword(user);
            });
        });
        card.addView(send, Ui.wide());
        back(card);
    }

    /** Step 2: code, new password and its repeat. */
    private void newPassword(String user) {
        LinearLayout card = card(page(), "تعیین رمز جدید");
        TextView info = Ui.text(a, "اگر این شماره ثبت شده باشد، کد برای آن پیامک می‌شود", 12, Ui.MUTED);
        info.setGravity(Gravity.CENTER);
        card.addView(info, Screens.margins(Ui.wide(), a, 0, 0, 0, 12));
        EditText code = field(card, IconView.KEY, "کد پیامک‌شده", InputType.TYPE_CLASS_NUMBER, false);
        int secret = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;
        EditText first = field(card, IconView.LOCK, "رمز جدید (حداقل ۶ نویسه)", secret, true);
        EditText second = field(card, IconView.LOCK, "تکرار رمز جدید", secret, true);
        TextView message = message(card);
        TextView save = Screens.primary(a, "تغییر رمز");
        Ui.click(save, () -> {
            String p = first.getText().toString();
            if (p.length() < 6) message.setText("رمز باید حداقل ۶ نویسه باشد");
            else if (!p.equals(second.getText().toString())) message.setText("رمز و تکرار آن یکسان نیست");
            else {
                save.setEnabled(false);
                account.reset(user, Screens.latin(code.getText().toString().trim()), p, error -> {
                    save.setEnabled(true);
                    if (error != null) {
                        message.setText(error);
                        return;
                    }
                    vault.put("bio_pass", null);
                    Screens.toast(a, "رمز تغییر کرد؛ با رمز جدید وارد شوید");
                    login();
                });
            }
        });
        card.addView(save, Ui.wide());
        back(card);
    }

    private void back(LinearLayout card) {
        TextView back = Ui.text(a, "بازگشت به ورود", 12.5f, Ui.CYAN);
        back.setGravity(Gravity.CENTER);
        back.setPadding(0, dp(14), 0, dp(2));
        Ui.click(back, this::login);
        card.addView(back, Ui.wide());
    }
}
