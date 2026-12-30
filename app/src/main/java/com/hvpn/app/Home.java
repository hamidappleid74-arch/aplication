package com.hvpn.app;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import java.util.Map;

/** The home screen and the server list (also used alone as the servers tab). */
final class Home {
    interface Actions {
        void toggle();
        void open(int tab);
        void testDelay();
        void testServers();
        void select(int id);
        void auto(boolean on);
        void logout();
    }

    private final Activity a;
    private final Account account;
    private final Prober prober;
    private final Actions actions;

    private TextView badge, bellDot, gigs, ofTotal, percent, daysText, clockText, wallet, warning, news;
    private TextView buttonLabel, status, delay, mode;
    private RingView ring;
    private IconView power;
    private LinearLayout button, list;
    private FrameLayout halo;
    private Switch autoSwitch;
    private boolean filling;

    Home(Activity a, Account account, Prober prober, Actions actions) {
        this.a = a;
        this.account = account;
        this.prober = prober;
        this.actions = actions;
    }

    private int dp(int v) { return Ui.dp(a, v); }

    private TextView centered(String s, float sp, int color, int weight) {
        TextView v = Ui.text(a, s, sp, color, weight);
        v.setGravity(Gravity.CENTER);
        return v;
    }

    private LinearLayout.LayoutParams gap(int top, int bottom) {
        return Screens.margins(Ui.wide(), a, 0, top, 0, bottom);
    }

    void build(LinearLayout body) {
        body.addView(header(), gap(0, 14));

        LinearLayout cards = new LinearLayout(a);
        LinearLayout time = Ui.card(a, 10);
        time.setGravity(Gravity.CENTER);
        time.addView(Ui.icon(a, IconView.CLOCK, 36, Ui.GREEN));
        daysText = centered("", 22, Ui.TEXT, Ui.W_BOLD);
        clockText = centered("", 21, Ui.GREEN, Ui.W_BOLD);
        time.addView(daysText, gap(10, 6));
        time.addView(clockText, gap(0, 8));
        time.addView(centered("زمان باقی‌مانده", 11.5f, Ui.MUTED, Ui.W_REGULAR), Ui.wide());
        cards.addView(time, Screens.margins(new LinearLayout.LayoutParams(0, dp(172), 1), a, 0, 0, 6, 0));

        FrameLayout data = new FrameLayout(a);
        data.setBackground(Ui.box(a, 22, Ui.CARD, Ui.STROKE, 1));
        ring = new RingView(a);
        data.addView(ring, new FrameLayout.LayoutParams(dp(150), dp(150), Gravity.CENTER));
        LinearLayout inside = new LinearLayout(a);
        inside.setOrientation(LinearLayout.VERTICAL);
        inside.setGravity(Gravity.CENTER);
        gigs = centered("", 19, Ui.TEXT, Ui.W_BOLD);
        ofTotal = centered("", 9.5f, Ui.MUTED, Ui.W_REGULAR);
        inside.addView(gigs);
        inside.addView(ofTotal, gap(5, 0));
        data.addView(inside, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        percent = Ui.pill(a, "", Ui.GREEN, Ui.CARD_HI, Ui.STROKE);
        data.addView(percent, new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
        cards.addView(data, Screens.margins(new LinearLayout.LayoutParams(0, dp(172), 1), a, 6, 0, 0, 0));
        body.addView(cards, Ui.wide());

        LinearLayout renew = new LinearLayout(a);
        renew.setGravity(Gravity.CENTER_VERTICAL);
        renew.setPadding(dp(14), dp(8), dp(8), dp(8));
        renew.setBackground(Ui.box(a, 20, Ui.CARD, Ui.STROKE_SOFT, 1));
        renew.addView(Ui.icon(a, IconView.WALLET, 20, Ui.CYAN));
        wallet = Ui.text(a, "", 12.5f, Ui.TEXT);
        wallet.setPaddingRelative(dp(8), 0, 0, 0);
        renew.addView(wallet, Ui.rowParams(1));
        TextView renewButton = Screens.primary(a, "تمدید اشتراک");
        renewButton.setTextSize(12.5f);
        renewButton.setMinHeight(dp(36));
        renewButton.setPadding(dp(16), 0, dp(16), 0);
        Ui.click(renewButton, () -> actions.open(MainActivity.WALLET));
        renew.addView(renewButton);
        body.addView(renew, gap(10, 0));

        news = Ui.text(a, "", 12.5f, Ui.AMBER, Ui.W_MEDIUM);
        news.setPadding(dp(14), dp(10), dp(14), dp(10));
        news.setBackground(Ui.box(a, 16, Ui.CARD, 0x66F2B54B, 1));
        Ui.click(news, () -> actions.open(MainActivity.NEWS));
        body.addView(news, gap(8, 0));
        warning = centered("", 13, Ui.RED, Ui.W_BOLD);
        warning.setPadding(dp(14), dp(10), dp(14), dp(10));
        warning.setBackground(Ui.box(a, 16, Ui.CARD, 0x66FF6B6B, 1));
        body.addView(warning, gap(8, 0));

        halo = new FrameLayout(a);
        for (int size : new int[]{206, 178}) {
            View circle = new View(a);
            circle.setBackground(Ui.oval(a, 0x0A2EE6A0, 0x442EE6A0, 1.5f));
            halo.addView(circle, new FrameLayout.LayoutParams(dp(size), dp(size), Gravity.CENTER));
        }
        button = new LinearLayout(a);
        button.setOrientation(LinearLayout.VERTICAL);
        button.setGravity(Gravity.CENTER);
        FrameLayout emblem = new FrameLayout(a);
        emblem.addView(Ui.icon(a, IconView.SHIELD, 62, Ui.GREEN));
        power = Ui.icon(a, IconView.POWER, 26, Ui.GREEN);
        emblem.addView(power, new FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER));
        button.addView(emblem, new LinearLayout.LayoutParams(dp(62), dp(62)));
        buttonLabel = centered("", 16, Ui.TEXT, Ui.W_BOLD);
        button.addView(buttonLabel, gap(8, 0));
        Ui.click(button, actions::toggle);
        halo.addView(button, new FrameLayout.LayoutParams(dp(146), dp(146), Gravity.CENTER));
        body.addView(halo, new LinearLayout.LayoutParams(-1, dp(222)));

        status = Ui.pill(a, "", Ui.TEXT, Ui.CARD_HI, Ui.STROKE);
        body.addView(status, Ui.wrap());
        delay = Ui.pill(a, "", Ui.TEXT, Ui.CARD, Ui.STROKE);
        delay.setMinHeight(dp(32));
        Ui.click(delay, actions::testDelay);
        body.addView(delay, Screens.margins(Ui.wrap(), a, 0, 8, 0, 0));

        servers(body);
    }

    private View header() {
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        IconView gear = Ui.icon(a, IconView.GEAR, 26, Ui.TEXT);
        Ui.click(gear, () -> actions.open(MainActivity.PROFILE));
        row.addView(gear);
        FrameLayout bell = new FrameLayout(a);
        bell.addView(Ui.icon(a, IconView.BELL, 26, Ui.TEXT));
        bellDot = centered("", 9, Ui.WHITE, Ui.W_BOLD);
        bellDot.setBackground(Ui.oval(a, Ui.RED, 0, 0));
        bell.addView(bellDot, new FrameLayout.LayoutParams(dp(15), dp(15), Gravity.TOP | Gravity.RIGHT));
        Ui.click(bell, () -> actions.open(MainActivity.NEWS));
        row.addView(bell, Screens.margins(new LinearLayout.LayoutParams(dp(28), dp(28)), a, 10, 0, 0, 0));
        TextView logo = Ui.text(a, "HVPN", 24, Ui.CYAN, Ui.W_BOLD);
        Ui.gradientText(logo, Ui.CYAN, Ui.GREEN);
        row.addView(logo, Screens.margins(Ui.wrap(), a, 14, 0, 0, 0));
        row.addView(new View(a), Ui.rowParams(1));

        LinearLayout chip = new LinearLayout(a);
        chip.setGravity(Gravity.CENTER_VERTICAL);
        chip.setPadding(dp(8), dp(6), dp(10), dp(6));
        chip.setBackground(Ui.box(a, 14, Ui.CARD, Ui.STROKE, 1));
        LinearLayout names = new LinearLayout(a);
        names.setOrientation(LinearLayout.VERTICAL);
        names.setGravity(Gravity.LEFT);
        names.addView(Ui.text(a, account.username(), 12.5f, Ui.TEXT, Ui.W_BOLD));
        badge = Ui.pill(a, "VIP", Ui.INK, Ui.GREEN, Ui.GREEN);
        badge.setTextSize(9.5f);
        badge.setPadding(dp(8), dp(1), dp(8), dp(1));
        names.addView(badge, Screens.margins(Ui.wrap(), a, 0, 4, 0, 0));
        chip.addView(names);
        IconView avatar = Ui.icon(a, IconView.PROFILE, 30, Ui.CYAN);
        chip.addView(avatar, Screens.margins(new LinearLayout.LayoutParams(dp(30), dp(30)), a, 8, 0, 0, 0));
        Ui.click(chip, () -> actions.open(MainActivity.PROFILE));
        row.addView(chip);
        return row;
    }

    /** Server list with the automatic/manual switch and the two buttons under it. */
    void servers(LinearLayout body) {
        LinearLayout title = new LinearLayout(a);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.addView(Ui.text(a, "انتخاب سرور", 15, Ui.TEXT, Ui.W_BOLD));
        title.addView(new View(a), Ui.rowParams(1));
        mode = Ui.text(a, "", 12, Ui.MUTED, Ui.W_MEDIUM);
        title.addView(mode);
        autoSwitch = new Switch(a);
        autoSwitch.setOnCheckedChangeListener((v, on) -> { if (!filling) actions.auto(on); });
        title.addView(autoSwitch, Screens.margins(Ui.wrap(), a, 8, 0, 0, 0));
        body.addView(title, gap(16, 8));

        list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        body.addView(list, Ui.wide());

        LinearLayout buttons = new LinearLayout(a);
        buttons.addView(Screens.ghost(a, IconView.EXIT, "خروج از حساب", Ui.TEXT, actions::logout),
                Screens.margins(Ui.rowParams(1), a, 0, 0, 5, 0));
        buttons.addView(Screens.ghost(a, IconView.REFRESH, "تست دوباره سرورها", Ui.TEXT, actions::testServers),
                Screens.margins(Ui.rowParams(1), a, 5, 0, 0, 0));
        body.addView(buttons, gap(8, 4));
    }

    /** Numbers that change every second. Does nothing on the servers tab. */
    void updateAccount() {
        if (ring == null) return;
        long quota = account.quota(), left = account.remaining(), seconds = account.secondsLeft();
        String blocked = account.blocked();
        float share = quota > 0 ? (float) ((double) left / quota) : 0;
        ring.setProgress(share);
        gigs.setText(Ui.size(left));
        ofTotal.setText("باقی‌مانده از " + Ui.sizeShort(quota));
        percent.setText("٪" + Ui.fa(String.format(java.util.Locale.US, "%.1f", share * 100)));
        daysText.setText(Ui.num(seconds < 0 ? account.days() : seconds / 86400) + " روز");
        clockText.setText(seconds < 0 ? "آمادهٔ شروع" : Ui.clock(seconds % 86400));
        wallet.setText("کیف پول: " + Ui.money(account.wallet()) + " تومان");
        badge.setText(blocked == null ? "VIP" : "غیرفعال");
        warning.setVisibility(blocked == null && account.online() ? View.GONE : View.VISIBLE);
        warning.setText(blocked != null ? blocked : "ارتباط با سایت قطع است");
        int unread = account.unreadNews().size();
        bellDot.setVisibility(unread > 0 ? View.VISIBLE : View.GONE);
        bellDot.setText(Ui.num(Math.min(unread, 9)));
        news.setVisibility(unread > 0 ? View.VISIBLE : View.GONE);
        if (unread > 0) news.setText("اطلاعیه: " + account.unreadNews().get(0).title);
    }

    void updateState() {
        if (ring == null) return;
        HvpnService.State s = HvpnService.state;
        boolean on = s == HvpnService.State.ON, busy = s == HvpnService.State.CONNECTING;
        int color = on ? Ui.GREEN : busy ? Ui.AMBER : Ui.MUTED;
        button.setBackground(Ui.rippleOf(Ui.oval(a, on ? 0xE0183C38 : Ui.CARD_HI, color, 3)));
        for (int i = 0; i < 2; i++) halo.getChildAt(i).setAlpha(on ? 1f : 0.35f);
        power.setTint(color);
        buttonLabel.setText(on ? "قطع اتصال" : busy ? "لغو" : "اتصال");
        String error = HvpnService.error;
        status.setText(on ? "● متصل به سرور ایمن" : busy ? "● در حال اتصال…"
                : error != null ? error : "● قطع");
        status.setTextColor(on ? Ui.GREEN : busy ? Ui.AMBER : error != null ? Ui.RED : Ui.MUTED);
        long ms = HvpnService.delayMs;
        delay.setVisibility(on ? View.VISIBLE : View.GONE);
        delay.setText(ms == HvpnService.TESTING ? "در حال تست Real Delay…"
                : ms > 0 ? "\u2066Real Delay: " + ms + " ms\u2069" : "سرور پاسخ نداد؛ برای تست دوباره بزنید");
        delay.setTextColor(ms == HvpnService.FAILED ? Ui.RED : Ui.TEXT);
    }

    void updateServers() {
        if (list == null) return;
        boolean auto = account.pinned() == -1;
        filling = true;
        autoSwitch.setChecked(auto);
        filling = false;
        mode.setText(auto ? "اتصال خودکار" : "انتخاب دستی");
        list.removeAllViews();
        if (account.servers().isEmpty()) {
            list.addView(centered("سروری برای نمایش وجود ندارد", 13, Ui.MUTED, Ui.W_REGULAR), gap(8, 8));
            return;
        }
        Map<Integer, Long> delays = prober.delays();
        for (Account.Server s : account.servers()) {
            boolean active = s.id == HvpnService.currentServer, pinned = s.id == account.pinned();
            LinearLayout row = new LinearLayout(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(dp(64));
            row.setPadding(dp(14), dp(8), dp(14), dp(8));
            row.setBackground(Ui.rippleOf(Ui.box(a, 16, Ui.CARD,
                    active ? Ui.GREEN : pinned ? Ui.CYAN : Ui.STROKE_SOFT, active || pinned ? 1.5f : 1)));
            row.addView(new FlagView(a, s.name), new LinearLayout.LayoutParams(dp(34), dp(34)));
            LinearLayout names = new LinearLayout(a);
            names.setOrientation(LinearLayout.VERTICAL);
            names.addView(Ui.text(a, s.name, 14, Ui.TEXT, Ui.W_BOLD));
            if (active || pinned) names.addView(Ui.text(a, active ? "سرور فعال" : "انتخاب شما", 11,
                    active ? Ui.GREEN : Ui.CYAN), Screens.margins(Ui.wrap(), a, 0, 5, 0, 0));
            row.addView(names, Screens.margins(Ui.rowParams(1), a, 12, 0, 8, 0));
            Long ms = delays.get(s.id);
            boolean ok = ms != null && ms > 0;
            row.addView(Ui.text(a, ms == null ? "…" : ok ? "\u2066" + ms + " ms\u2069" : "ناموفق", 12.5f,
                    ok ? Ui.GREEN : Ui.MUTED));
            row.addView(Ui.icon(a, IconView.SIGNAL, 18, ok ? Ui.GREEN : Ui.DIM),
                    Screens.margins(new LinearLayout.LayoutParams(dp(18), dp(18)), a, 8, 0, 0, 0));
            Ui.click(row, () -> actions.select(s.id));
            list.addView(row, gap(0, 8));
        }
    }
}
