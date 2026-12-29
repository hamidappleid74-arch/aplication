package com.hvpn.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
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
import android.text.TextUtils;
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

    private Store store;
    private TextView button, status, delay;
    private LinearLayout list;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(20), dp(24), dp(20), dp(24));
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        TextView title = text("HVPN", 24, TEXT);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        button = text("", 22, TEXT);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setGravity(Gravity.CENTER);
        button.setOnClickListener(v -> toggle());
        LinearLayout.LayoutParams big = new LinearLayout.LayoutParams(dp(190), dp(190));
        big.setMargins(0, dp(36), 0, dp(24));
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

        LinearLayout actions = new LinearLayout(this);
        actions.addView(action("چسباندن از کلیپ‌بورد", v -> paste()), weight());
        actions.addView(action("افزودن دستی", v -> addDialog()), weight());
        LinearLayout.LayoutParams row = wide();
        row.setMargins(0, dp(24), 0, dp(12));
        root.addView(actions, row);

        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        root.addView(list, wide());

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.setFillViewport(true);
        scroll.addView(root);
        setContentView(scroll);

        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2);
    }

    @Override protected void onStart() {
        super.onStart();
        HvpnService.listener = this::render;
        render();
        renderList();
    }

    @Override protected void onStop() {
        HvpnService.listener = null;
        super.onStop();
    }

    private void toggle() {
        if (HvpnService.state != HvpnService.State.OFF) {
            send(HvpnService.ACTION_STOP);
            return;
        }
        if (store.selected() == null) {
            toast("اول یک کانفیگ اضافه کنید");
            addDialog();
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
        list.removeAllViews();
        List<ConfigBuilder.Item> items = store.all();
        if (items.isEmpty()) {
            TextView empty = text("هنوز کانفیگی ندارید. لینک vless، vmess، trojan، ss، hysteria2 یا JSON اضافه کنید.", 14, MUTED);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, dp(20), 0, 0);
            list.addView(empty);
        }
        for (int i = 0; i < items.size(); i++) {
            int index = i;
            boolean selected = i == store.selectedIndex();
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(dp(60));
            row.setPadding(dp(16), 0, dp(4), 0);
            row.setBackground(ripple(card(selected ? GREEN : CARD)));
            row.setSelected(selected);
            row.setOnClickListener(v -> select(index));

            TextView name = text(items.get(i).name, 15, TEXT);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            row.addView(name, weight());

            TextView del = text("حذف", 13, MUTED);
            del.setGravity(Gravity.CENTER);
            del.setMinHeight(dp(48));
            del.setMinWidth(dp(56));
            del.setOnClickListener(v -> new AlertDialog.Builder(this)
                    .setMessage("«" + items.get(index).name + "» حذف شود؟")
                    .setPositiveButton("حذف", (d, w) -> delete(index))
                    .setNegativeButton("انصراف", null).show());
            row.addView(del);

            LinearLayout.LayoutParams p = wide();
            p.setMargins(0, dp(4), 0, dp(4));
            list.addView(row, p);
        }
    }

    private void select(int index) {
        if (index == store.selectedIndex()) return;
        store.save(store.all(), index);
        renderList();
        // Switch servers right away when a connection is up.
        if (HvpnService.state != HvpnService.State.OFF) startVpn();
    }

    private void delete(int index) {
        List<ConfigBuilder.Item> items = store.all();
        int sel = store.selectedIndex();
        if (index >= items.size()) return;
        items.remove(index);
        if (index == sel && HvpnService.state != HvpnService.State.OFF) send(HvpnService.ACTION_STOP);
        store.save(items, index < sel ? sel - 1 : index == sel ? 0 : sel);
        renderList();
    }

    private void paste() {
        ClipData clip = getSystemService(ClipboardManager.class).getPrimaryClip();
        CharSequence t = clip == null || clip.getItemCount() == 0 ? null : clip.getItemAt(0).coerceToText(this);
        add(t == null ? "" : t.toString());
    }

    private void addDialog() {
        EditText input = new EditText(this);
        input.setHint("vless:// …");
        input.setMinLines(4);
        input.setMaxLines(10);
        input.setGravity(Gravity.TOP | Gravity.LEFT);
        input.setTextDirection(View.TEXT_DIRECTION_LTR);
        new AlertDialog.Builder(this).setTitle("لینک یا JSON کانفیگ").setView(input)
                .setPositiveButton("افزودن", (d, w) -> add(input.getText().toString()))
                .setNegativeButton("انصراف", null).show();
    }

    private void add(String text) {
        ConfigBuilder.ImportResult r = ConfigBuilder.importText(text);
        if (r.items.isEmpty()) {
            toast(r.error == null ? "کانفیگی پیدا نشد" : r.error);
            return;
        }
        List<ConfigBuilder.Item> items = store.all();
        boolean off = HvpnService.state == HvpnService.State.OFF;
        int selected = off ? items.size() : store.selectedIndex();
        items.addAll(r.items);
        store.save(items, selected);
        renderList();
        String msg = r.items.size() + " کانفیگ اضافه شد";
        if (r.error != null) msg += "؛ بعضی خط‌ها نامعتبر بود";
        if (r.insecureIgnored) msg += "\nگزینهٔ allowInsecure در هستهٔ جدید حذف شده و نادیده گرفته شد";
        toast(msg);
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
