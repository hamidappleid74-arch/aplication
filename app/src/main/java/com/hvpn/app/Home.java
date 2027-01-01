package com.hvpn.app;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;
import java.util.Map;

/** The only signed-in screen: usage, connect button and server list. */
final class Home {
    interface Actions {
        void toggle();
        void buy();
        void testDelay();
        void testServers();
        void select(int id);
        void auto(boolean on);
        void readNews(Account.News n);
        void logout();
    }

    private final Activity a;
    private final Account account;
    private final Prober prober;
    private final Actions actions;

    private TextView gigs, unit, percent, ofTotal, timeText, warning, newsTitle, newsBody;
    private TextView button, status, delay, mode;
    private View dot;
    private RingView ring;
    private LinearLayout news, delayRow, list;
    private FrameLayout halo;
    private TextView offline;
    private final Map<Integer, TextView> limitNotes = new java.util.HashMap<>();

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

    private static void text(TextView v, String s) {
        if (!s.contentEquals(v.getText())) v.setText(s);
    }

    /** روی صفحه‌های به‌اندازهٔ کافی بلند فقط فهرست سرورها اسکرول می‌شود. */
    boolean fixed() { return a.getResources().getConfiguration().screenHeightDp >= 660; }

    private TextView title, deviceMax, deviceUsed;

    private View bottomRow() {
        LinearLayout row = new LinearLayout(a);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        LinearLayout card = new LinearLayout(a);
        card.setGravity(Gravity.CENTER);
        card.setMinimumHeight(dp(52));
        card.setBackground(Ui.rippleOf(Ui.box(a, 16, Ui.CARD, Ui.STROKE, 1)));
        card.addView(Ui.icon(a, IconView.PHONE, 20, Ui.TEXT));
        LinearLayout words = new LinearLayout(a);
        words.setOrientation(LinearLayout.VERTICAL);
        words.setPaddingRelative(dp(8), 0, 0, 0);
        deviceMax = Ui.text(a, "", 12, Ui.TEXT, Ui.W_BOLD);
        deviceUsed = Ui.text(a, "", 11, Ui.MUTED);
        words.addView(deviceMax);
        words.addView(deviceUsed);
        card.addView(words);
        Ui.click(card, () -> {
            List<String> names = account.devices();
            new android.app.AlertDialog.Builder(a, android.R.style.Theme_Material_Light_Dialog_Alert)
                    .setTitle("دستگاه‌های شما")
                    .setItems(names.isEmpty() ? new String[]{"هنوز دریافت نشده"} : names.toArray(new String[0]), null)
                    .setPositiveButton("بستن", null)
                    .show();
        });
        row.addView(card, Ui.rowParams(1));
        LinearLayout test = Screens.ghost(a, IconView.REFRESH, "تست دوباره سرورها", Ui.TEXT, actions::testServers);
        row.addView(test, Screens.margins(Ui.rowParams(1), a, 8, 0, 0, 0));
        return row;
    }

    void build(LinearLayout body) {
        body.addView(header(), gap(0, 14));
        offline = Net.banner(a);
        body.addView(offline, gap(0, 10));
        warning = centered("", 13, Ui.RED, Ui.W_BOLD);
        warning.setPadding(dp(14), dp(10), dp(14), dp(10));
        warning.setBackground(Ui.box(a, 16, Ui.SOFT_RED, 0x55E5484D, 1));
        body.addView(warning, gap(0, 10));
        body.addView(announcement(), gap(0, 12));
        body.addView(usage(), gap(0, 6));
        connectButton(body);
        servers(body);
    }

    private View header() {
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        // HVPN on the left, buttons on the right, as in the design.
        row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        row.addView(Ui.text(a, "HVPN", 22, Ui.ACCENT, Ui.W_BOLD));
        row.addView(new View(a), new LinearLayout.LayoutParams(0, 0, 1)); // ارتفاع صفر تا سربرگ کل صفحه را نگیرد

        LinearLayout buy = chip(IconView.CART, "خرید / تمدید", Ui.WHITE,
                Ui.grad(a, 12, Ui.ACCENT, Ui.VIOLET, false));
        Ui.shadow(a, buy);
        Ui.click(buy, actions::buy);
        row.addView(buy, new LinearLayout.LayoutParams(-2, dp(40)));
        LinearLayout out = chip(IconView.POWER, "خروج", Ui.RED, Ui.box(a, 12, Ui.SOFT_RED, 0x55E5484D, 1));
        Ui.click(out, actions::logout);
        LinearLayout.LayoutParams outParams = new LinearLayout.LayoutParams(-2, dp(40));
        outParams.leftMargin = dp(12);
        row.addView(out, outParams);
        return row;
    }

    private LinearLayout chip(int icon, String label, int color, GradientDrawable bg) {
        LinearLayout l = new LinearLayout(a);
        l.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        l.setGravity(Gravity.CENTER);
        l.setPadding(dp(14), 0, dp(14), 0);
        l.setBackground(Ui.rippleOf(bg));
        l.addView(Ui.icon(a, icon, 18, color));
        TextView t = Ui.text(a, label, 13, color, Ui.W_BOLD);
        t.setPaddingRelative(dp(6), 0, 0, 0);
        l.addView(t);
        return l;
    }

    /** Banner of the newest unread announcement, above the usage card. */
    private View announcement() {
        news = new LinearLayout(a);
        news.setGravity(Gravity.CENTER_VERTICAL);
        news.setPadding(dp(12), dp(9), dp(12), dp(9));
        news.setBackground(Ui.rippleOf(Ui.grad(a, 20, Ui.VIOLET, Ui.ACCENT, false)));
        Ui.shadow(a, news);
        FrameLayout bell = new FrameLayout(a);
        bell.setBackground(Ui.oval(a, 0x33FFFFFF, 0, 0));
        bell.addView(Ui.icon(a, IconView.BELL, 22, Ui.WHITE), new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER));
        news.addView(bell, new LinearLayout.LayoutParams(dp(42), dp(42)));
        LinearLayout words = new LinearLayout(a);
        words.setOrientation(LinearLayout.VERTICAL);
        newsTitle = Ui.text(a, "", 14, Ui.WHITE, Ui.W_BOLD);
        newsBody = Ui.text(a, "", 12, 0xE6FFFFFF);
        newsBody.setMaxLines(1);
        newsBody.setEllipsize(android.text.TextUtils.TruncateAt.END);
        newsBody.setLineSpacing(0, 1.25f);
        words.addView(newsTitle);
        words.addView(newsBody, gap(3, 0));
        news.addView(words, Screens.margins(Ui.rowParams(1), a, 12, 0, 0, 0));
        Ui.click(news, () -> {
            List<Account.News> all = account.news();
            if (!all.isEmpty()) actions.readNews(all.get(all.size() - 1));
        });
        return news;
    }

    private View usage() {
        LinearLayout card = Ui.card(a, 10);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        card.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout gauge = new LinearLayout(a);
        gauge.setOrientation(LinearLayout.VERTICAL);
        gauge.setGravity(Gravity.CENTER_HORIZONTAL);
        FrameLayout arc = new FrameLayout(a);
        ring = new RingView(a);
        arc.addView(ring, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout inside = new LinearLayout(a);
        inside.setOrientation(LinearLayout.VERTICAL);
        inside.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout value = new LinearLayout(a);
        value.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        gigs = Ui.text(a, "", 20, Ui.TEXT, Ui.W_BOLD);
        unit = Ui.text(a, "", 11, Ui.TEXT, Ui.W_BOLD);
        unit.setPadding(dp(3), 0, 0, 0);
        value.addView(gigs);
        value.addView(unit);
        percent = centered("", 11, Ui.ACCENT, Ui.W_MEDIUM);
        inside.addView(value, Ui.wrap());
        inside.addView(percent, Screens.margins(Ui.wrap(), a, 0, 2, 0, 0));
        arc.addView(inside, new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
        gauge.addView(arc, new LinearLayout.LayoutParams(dp(132), dp(76)));
        ofTotal = centered("", 14, Ui.TEXT, Ui.W_MEDIUM);
        gauge.addView(ofTotal, gap(6, 2));
        card.addView(gauge, Ui.rowParams(1));

        LinearLayout info = new LinearLayout(a);
        info.setOrientation(LinearLayout.VERTICAL);
        LinearLayout who = row();
        who.addView(Ui.icon(a, IconView.PROFILE, 18, Ui.ACCENT));
        TextView userLabel = Ui.text(a, "کاربر :", 12, Ui.MUTED, Ui.W_MEDIUM);
        userLabel.setPaddingRelative(dp(5), 0, 0, 0);
        who.addView(userLabel);
        TextView name = Ui.text(a, account.username(), 13, Ui.TEXT, Ui.W_BOLD);
        name.setSingleLine(true);
        name.setPaddingRelative(dp(5), 0, dp(5), 0);
        who.addView(name, Ui.rowParams(1));
        info.addView(who, gap(0, 8));
        LinearLayout time = row();
        time.addView(Ui.icon(a, IconView.CLOCK, 20, Ui.ACCENT));
        LinearLayout lines = new LinearLayout(a);
        lines.setOrientation(LinearLayout.VERTICAL);
        timeText = Ui.text(a, "", 16, Ui.TEXT, Ui.W_BOLD);
        lines.addView(timeText);
        lines.addView(Ui.text(a, "زمان باقی‌مانده", 13, Ui.MUTED), gap(4, 0));
        time.addView(lines, Screens.margins(Ui.rowParams(1), a, 7, 0, 0, 0));
        info.addView(time, Ui.wide());
        card.addView(info, Screens.margins(new LinearLayout.LayoutParams(0, -2, 1.2f), a, 8, 0, 0, 0));
        return card;
    }

    private LinearLayout row() {
        LinearLayout l = new LinearLayout(a);
        l.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.setPadding(dp(9), dp(8), dp(9), dp(8));
        l.setBackground(Ui.box(a, 14, 0xFFFAFAFF, Ui.STROKE, 1));
        return l;
    }

    private void connectButton(LinearLayout body) {
        halo = new FrameLayout(a);
        halo.addView(new View(a), new FrameLayout.LayoutParams(dp(140), dp(140), Gravity.CENTER));
        halo.addView(new View(a), new FrameLayout.LayoutParams(dp(122), dp(122), Gravity.CENTER));
        button = centered("", 16, Ui.WHITE, Ui.W_BOLD);
        Ui.click(button, actions::toggle);
        halo.addView(button, new FrameLayout.LayoutParams(dp(98), dp(98), Gravity.CENTER));
        body.addView(halo, new LinearLayout.LayoutParams(-1, dp(148)));

        LinearLayout state = new LinearLayout(a);
        state.setGravity(Gravity.CENTER);
        dot = new View(a);
        state.addView(dot, new LinearLayout.LayoutParams(dp(12), dp(12)));
        status = centered("", 15, Ui.TEXT, Ui.W_BOLD);
        status.setPaddingRelative(dp(8), 0, 0, 0);
        state.addView(status);
        body.addView(state, gap(0, 0));

        delayRow = new LinearLayout(a);
        delayRow.setGravity(Gravity.CENTER);
        delayRow.setPadding(0, dp(8), 0, dp(4));
        delayRow.addView(Ui.icon(a, IconView.SIGNAL, 16, Ui.GREEN));
        delay = Ui.text(a, "", 13, Ui.MUTED);
        delay.setPaddingRelative(dp(6), 0, 0, 0);
        delayRow.addView(delay);
        Ui.click(delayRow, actions::testDelay);
        body.addView(delayRow, Ui.wide());
    }

    private View divider() {
        View v = new View(a);
        v.setBackgroundColor(Ui.STROKE);
        return v;
    }

    private void servers(LinearLayout body) {
        body.addView(divider(), Screens.margins(new LinearLayout.LayoutParams(-1, dp(1)), a, 0, 6, 0, 6));
        LinearLayout title = new LinearLayout(a);
        title.setGravity(Gravity.CENTER_VERTICAL);
        TextView heading = Ui.text(a, "انتخاب سرور", 14, Ui.TEXT, Ui.W_BOLD);
        this.title = heading;
        title.addView(heading, Ui.rowParams(1));
        mode = Ui.pill(a, "", Ui.TEXT, Ui.SOFT, Ui.STROKE);
        Ui.click(mode, () -> actions.auto(account.pinned() != -1));
        TextView kind = Ui.text(a, "نوع اتصال :", 12.5f, Ui.MUTED, Ui.W_MEDIUM);
        kind.setPadding(dp(6), 0, dp(6), 0);
        title.addView(kind);
        title.addView(mode);
        body.addView(title, gap(0, 10));

        list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        android.widget.ScrollView scroll = new android.widget.ScrollView(a);
        scroll.addView(list, new FrameLayout.LayoutParams(-1, -2));
        body.addView(scroll, fixed() ? new LinearLayout.LayoutParams(-1, 0, 1) : Ui.wide());

        body.addView(bottomRow(), gap(6, 0));
    }

    void online(boolean up) {
        if (offline != null) offline.setVisibility(up ? View.GONE : View.VISIBLE);
    }

    /** Numbers that change every second. */
    void updateAccount() {
        if (ring == null) return;
        long quota = account.quota(), left = account.remaining(), seconds = account.secondsLeft();
        String blocked = account.blocked();
        float share = quota > 0 ? (float) ((double) left / quota) : 0;
        ring.setProgress(share);
        boolean big = left >= 1073741824L;
        text(gigs, String.format(java.util.Locale.US, "%.2f", left / (big ? 1073741824.0 : 1048576.0)));
        text(unit, big ? "GB" : "MB");
        text(percent, String.format(java.util.Locale.US, "%.1f%%", share * 100));
        text(ofTotal, "باقیمانده از " + Ui.sizeShort(quota));
        text(timeText, seconds < 0 ? Ui.num(account.days()) + " روز · آمادهٔ شروع"
                // بالای ۲۴ ساعت فقط روز؛ کمتر از آن شمارش معکوس.
                : seconds >= 86400 ? Ui.num(seconds / 86400) + " روز" : Ui.clock(seconds));
        warning.setVisibility(blocked == null && account.online() ? View.GONE : View.VISIBLE);
        text(warning, blocked != null ? blocked : "ارتباط با سایت برقرار نیست");
        // The red strip for no internet already says enough.
        if (blocked == null && offline.getVisibility() == View.VISIBLE) warning.setVisibility(View.GONE);
        text(deviceMax, "تعداد دستگاه مجاز " + Ui.num(account.deviceLimit()));
        text(deviceUsed, "استفاده شده : " + Ui.num(account.devices().size()) + " عدد");
        for (Account.Server s : account.servers()) {
            TextView note = limitNotes.get(s.id);
            if (note != null) {
                text(note, limitText(s));
                note.setTextColor(s.full() ? Ui.RED : Ui.AMBER);
            }
        }
        List<Account.News> all = account.news();
        news.setVisibility(all.isEmpty() ? View.GONE : View.VISIBLE);
        if (!all.isEmpty()) {
            Account.News latest = all.get(all.size() - 1);
            text(newsTitle, latest.title);
            text(newsBody, latest.body);
        }
    }

    void updateState() {
        if (ring == null) return;
        HvpnService.State s = HvpnService.state;
        boolean on = s == HvpnService.State.ON, busy = s == HvpnService.State.CONNECTING;
        int ringColor = on ? Ui.GREEN : busy ? Ui.AMBER : Ui.ACCENT;
        halo.getChildAt(0).setBackground(Ui.oval(a, ringColor & 0x0FFFFFFF, ringColor & 0x55FFFFFF, 1.5f));
        halo.getChildAt(1).setBackground(Ui.oval(a, Ui.WHITE, ringColor, 4));
        GradientDrawable fill = Ui.grad(a, 0, on ? Ui.MINT : busy ? 0xFFF5B342 : Ui.VIOLET,
                on ? Ui.TEAL : busy ? Ui.AMBER : Ui.ACCENT, true);
        fill.setShape(GradientDrawable.OVAL);
        button.setBackground(Ui.rippleOf(fill));
        button.setText(on ? "قطع اتصال" : busy ? "لغو" : "اتصال");
        String error = HvpnService.error;
        status.setText(on ? "متصل شد" : busy ? "در حال اتصال…" : error != null ? error : "قطع");
        int color = on ? Ui.GREEN : busy ? Ui.AMBER : error != null ? Ui.RED : Ui.MUTED;
        status.setTextColor(color);
        dot.setBackground(Ui.oval(a, color, color & 0x44FFFFFF, 2));
        long ms = HvpnService.delayMs;
        delayRow.setVisibility(on ? View.VISIBLE : View.INVISIBLE);
        delay.setText(ms == HvpnService.TESTING ? "در حال تست Real Delay…"
                : ms > 0 ? "\u2066Real Delay: " + ms + " ms\u2069" : "سرور پاسخ نداد؛ برای تست دوباره بزنید");
    }

    void updateServers() {
        if (list == null) return;
        boolean auto = account.pinned() == -1;
        mode.setText(auto ? "خودکار" : "دستی");
        mode.setTextColor(auto ? Ui.ACCENT : Ui.MUTED);
        list.removeAllViews();
        limitNotes.clear();
        List<Account.Server> servers = account.servers();
        if (servers.isEmpty()) {
            title.setText("انتخاب سرور");
            list.addView(centered("سروری برای نمایش وجود ندارد", 13, Ui.MUTED, Ui.W_REGULAR), gap(8, 8));
            return;
        }
        Map<Integer, Long> delays = prober.delays();
        int alive = 0;
        for (Account.Server s : servers) {
            Long d = delays.get(s.id);
            if (!s.full() && d != null && d > 0) alive++;
        }
        title.setText("انتخاب سرور (" + Ui.num(alive) + " فعال)");
        for (Account.Server s : servers) {
            boolean full = s.full();
            boolean selected = !full && (HvpnService.currentServer == -1
                    ? s.id == account.pinned() : s.id == HvpnService.currentServer);
            LinearLayout row = new LinearLayout(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(dp(52));
            row.setPadding(dp(14), dp(7), dp(14), dp(7));
            row.setBackground(Ui.rippleOf(Ui.box(a, 16, selected ? 0xFFF0FCFA : Ui.CARD,
                    selected ? Ui.TEAL : Ui.STROKE, selected ? 1.5f : 1)));
            row.addView(new FlagView(a, s.name), new LinearLayout.LayoutParams(dp(30), dp(30)));
            LinearLayout names = new LinearLayout(a);
            names.setOrientation(LinearLayout.VERTICAL);
            names.addView(Ui.text(a, s.name, 14, Ui.TEXT, Ui.W_BOLD));
            if (s.limit > 0 || full) {
                TextView note = Ui.text(a, limitText(s), 11, full ? Ui.RED : Ui.AMBER);
                limitNotes.put(s.id, note);
                names.addView(note, Screens.margins(Ui.wrap(), a, 0, 5, 0, 0));
            }
            row.addView(names, Screens.margins(Ui.rowParams(1), a, 10, 0, 8, 0));
            Long ms = delays.get(s.id);
            boolean ok = !full && ms != null && ms > 0;
            row.addView(Ui.text(a, full ? "—" : ms == null ? "…" : ok ? "\u2066" + ms + " ms\u2069" : "ناموفق",
                    12.5f, ok ? Ui.GREEN : Ui.MUTED, Ui.W_MEDIUM));
            row.addView(Ui.icon(a, IconView.SIGNAL, 16, ok ? Ui.GREEN : Ui.DIM),
                    Screens.margins(new LinearLayout.LayoutParams(dp(16), dp(16)), a, 8, 0, 0, 0));
            Ui.click(row, () -> {
                if (full) Screens.toast(a, "محدودیت مصرف این سرور تمام شده است");
                else actions.select(s.id);
            });
            list.addView(row, gap(0, 8));
        }
    }

    private static String limitText(Account.Server s) {
        return s.full() ? "محدودیت مصرف این سرور تمام شده است"
                : "محدودیت مصرف " + Ui.sizeShort(s.limit) + " · مانده " + Ui.size(s.left);
    }
}
