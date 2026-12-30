package com.hvpn.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.text.InputType;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Wallet and plans, wallet reports, announcements and profile. Each returns its refresh action. */
final class Pages {
    private final Activity a;
    private final Account account;
    /** Set after opening the gateway, so the payment is checked when the user comes back. */
    boolean awaitingPayment;

    Pages(Activity a, Account account) {
        this.a = a;
        this.account = account;
    }

    private int dp(int v) { return Ui.dp(a, v); }

    private void heading(LinearLayout body, String title) {
        body.addView(Ui.text(a, title, 17, Ui.TEXT, Ui.W_BOLD), Screens.margins(Ui.wide(), a, 0, 6, 0, 12));
    }

    private LinearLayout box(LinearLayout parent) {
        LinearLayout card = Ui.card(a, 14);
        parent.addView(card, Screens.margins(Ui.wide(), a, 0, 0, 0, 10));
        return card;
    }

    private LinearLayout column(LinearLayout body) {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        body.addView(l, Ui.wide());
        return l;
    }

    private void line(LinearLayout card, String start, String end, int endColor) {
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(Ui.text(a, start, 13, Ui.TEXT), Ui.rowParams(1));
        row.addView(Ui.text(a, end, 13, endColor, Ui.W_BOLD));
        card.addView(row, Screens.margins(Ui.wide(), a, 0, 3, 0, 3));
    }

    private void note(LinearLayout parent, String text) {
        TextView v = Ui.text(a, text, 12.5f, Ui.MUTED);
        v.setGravity(Gravity.CENTER);
        parent.addView(v, Screens.margins(Ui.wide(), a, 0, 8, 0, 8));
    }

    Runnable wallet(LinearLayout body) {
        heading(body, "کیف پول و تمدید");
        LinearLayout top = box(body);
        top.addView(Ui.text(a, "موجودی کیف پول", 12, Ui.MUTED));
        TextView balance = Ui.text(a, "", 26, Ui.GREEN, Ui.W_BOLD);
        top.addView(balance, Screens.margins(Ui.wide(), a, 0, 8, 0, 0));

        LinearLayout charge = box(body);
        charge.addView(Ui.text(a, "شارژ کیف پول", 14, Ui.TEXT, Ui.W_BOLD));
        EditText amount = Screens.input(a, "مبلغ به تومان", InputType.TYPE_CLASS_NUMBER);
        amount.setBackground(Ui.box(a, 14, Ui.FIELD, Ui.STROKE, 1));
        LinearLayout chips = new LinearLayout(a);
        for (long v : new long[]{100000, 200000, 500000}) {
            TextView chip = Ui.pill(a, Ui.money(v), Ui.CYAN, Ui.FIELD, Ui.STROKE);
            Ui.click(chip, () -> amount.setText(String.valueOf(v)));
            chips.addView(chip, Screens.margins(Ui.rowParams(1), a, 3, 0, 3, 0));
        }
        charge.addView(chips, Screens.margins(Ui.wide(), a, 0, 10, 0, 10));
        charge.addView(amount, new LinearLayout.LayoutParams(-1, dp(50)));
        TextView pay = Screens.primary(a, "پرداخت آنلاین");
        Ui.click(pay, () -> pay(amount, pay));
        charge.addView(pay, Screens.margins(Ui.wide(), a, 0, 12, 0, 0));

        heading(body, "بسته‌های تمدید");
        LinearLayout plans = column(body);
        return () -> {
            balance.setText(Ui.money(account.wallet()) + " تومان");
            plans.removeAllViews();
            if (account.plans().isEmpty()) note(plans, "فعلاً بسته‌ای تعریف نشده است");
            for (Account.Plan p : account.plans()) {
                LinearLayout card = box(plans);
                line(card, p.name, Ui.money(p.price) + " تومان", Ui.GREEN);
                card.addView(Ui.text(a, Ui.sizeShort(p.quota) + " · " + Ui.num(p.days) + " روز", 12, Ui.MUTED),
                        Screens.margins(Ui.wide(), a, 0, 4, 0, 10));
                TextView renew = Screens.primary(a, "تمدید");
                renew.setMinHeight(dp(42));
                Ui.click(renew, () -> confirmRenew(p));
                card.addView(renew, Ui.wide());
            }
        };
    }

    private void pay(EditText field, TextView button) {
        long value;
        try {
            value = Long.parseLong(Screens.latin(field.getText().toString()).replaceAll("[^0-9]", ""));
        } catch (NumberFormatException e) {
            Screens.toast(a, "مبلغ را وارد کنید");
            return;
        }
        button.setEnabled(false);
        account.pay(value, (url, error) -> {
            button.setEnabled(true);
            if (error != null || url == null || !url.startsWith("https://")) {
                Screens.toast(a, error != null ? error : "نشانی درگاه نادرست است");
                return;
            }
            try {
                awaitingPayment = true;
                a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
            } catch (Exception e) {
                Screens.toast(a, "مرورگری برای باز کردن درگاه پیدا نشد");
            }
        });
    }

    private void confirmRenew(Account.Plan p) {
        if (account.wallet() < p.price) {
            Screens.toast(a, "موجودی کیف پول کافی نیست؛ اول کیف پول را شارژ کنید");
            return;
        }
        new AlertDialog.Builder(a, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("تمدید با " + p.name)
                .setMessage(Ui.money(p.price) + " تومان از کیف پول کم می‌شود. حجم و زمان باقی‌ماندهٔ فعلی "
                        + "با بستهٔ جدید جایگزین می‌شود.")
                .setNegativeButton("انصراف", null)
                .setPositiveButton("تمدید", (d, w) -> account.renew(p.id,
                        error -> Screens.toast(a, error != null ? error : "اشتراک شما تمدید شد")))
                .show();
    }

    Runnable reports(LinearLayout body) {
        heading(body, "گزارشات کیف پول");
        LinearLayout usage = box(body);
        LinearLayout list = column(body);
        account.reports(error -> { if (error != null) Screens.toast(a, error); });
        return () -> {
            usage.removeAllViews();
            line(usage, "موجودی", Ui.money(account.wallet()) + " تومان", Ui.GREEN);
            line(usage, "حجم مصرف‌شده", Ui.size(account.used()), Ui.CYAN);
            line(usage, "حجم باقی‌مانده", Ui.size(account.remaining()), Ui.CYAN);
            list.removeAllViews();
            if (!account.billingLoaded()) {
                note(list, "در حال دریافت گزارش…");
                return;
            }
            heading(list, "پرداخت‌های درگاه");
            if (account.payments().isEmpty()) note(list, "پرداختی ثبت نشده است");
            for (Account.Payment p : account.payments()) {
                LinearLayout card = box(list);
                boolean ok = p.status.equals("paid"), wait = p.status.equals("pending");
                line(card, Ui.money(p.amount) + " تومان", ok ? "موفق" : wait ? "در انتظار" : "ناموفق",
                        ok ? Ui.GREEN : wait ? Ui.AMBER : Ui.RED);
                String ref = p.ref == null || p.ref.isEmpty() || p.ref.equals("null") ? "" : " · پیگیری " + p.ref;
                card.addView(Ui.text(a, Ui.date(p.at) + ref, 11.5f, Ui.MUTED));
            }
            heading(list, "گردش کیف پول");
            if (account.log().isEmpty()) note(list, "گردشی ثبت نشده است");
            for (Account.LogEntry e : account.log()) {
                LinearLayout card = box(list);
                line(card, e.note, (e.amount > 0 ? "+" : "") + Ui.money(e.amount), e.amount > 0 ? Ui.GREEN : Ui.RED);
                card.addView(Ui.text(a, Ui.date(e.at) + " · موجودی " + Ui.money(e.balance), 11.5f, Ui.MUTED));
            }
        };
    }

    Runnable news(LinearLayout body) {
        heading(body, "اطلاعیه‌ها");
        LinearLayout list = column(body);
        return () -> {
            list.removeAllViews();
            if (account.news().isEmpty()) note(list, "اطلاعیه‌ای وجود ندارد");
            for (Account.News n : account.news()) {
                LinearLayout card = box(list);
                card.addView(Ui.text(a, n.title, 14.5f, Ui.TEXT, Ui.W_BOLD));
                TextView text = Ui.text(a, n.body, 13, Ui.MUTED);
                text.setLineSpacing(0, 1.3f);
                card.addView(text, Screens.margins(Ui.wide(), a, 0, 8, 0, 8));
                card.addView(Ui.text(a, Ui.date(n.at), 11, Ui.DIM));
            }
            account.markNewsSeen();
        };
    }

    Runnable profile(LinearLayout body, Runnable wallet, Runnable reports, Runnable news, Runnable logout) {
        heading(body, "حساب کاربری");
        LinearLayout info = box(body);
        add(body, IconView.WALLET, "کیف پول و تمدید", wallet);
        add(body, IconView.CHART, "گزارشات شارژ کیف پول", reports);
        add(body, IconView.BELL, "اطلاعیه‌ها", news);
        add(body, IconView.EXIT, "خروج از حساب", logout);
        return () -> {
            info.removeAllViews();
            line(info, "نام کاربری", String.valueOf(account.username()), Ui.TEXT);
            line(info, "موجودی کیف پول", Ui.money(account.wallet()) + " تومان", Ui.GREEN);
            line(info, "سقف دستگاه‌های متصل", Ui.num(account.maxDevices()) + " دستگاه", Ui.CYAN);
        };
    }

    private void add(LinearLayout body, int icon, String label, Runnable click) {
        body.addView(Screens.ghost(a, icon, label, Ui.TEXT, click), Screens.margins(Ui.wide(), a, 0, 0, 0, 10));
    }
}
