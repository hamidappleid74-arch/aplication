package com.hvpn.app;

import android.app.Activity;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** Helpers shared by all screens. */
final class Screens {
    private Screens() {}

    /** Puts the content over the backdrop, right to left. */
    static void show(Activity a, View content) {
        FrameLayout root = new FrameLayout(a);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.addView(new Backdrop(a));
        root.addView(content);
        a.setContentView(root);
    }

    static <T extends ViewGroup.MarginLayoutParams> T margins(T p, Activity a, int start, int top, int end, int bottom) {
        p.setMarginStart(Ui.dp(a, start));
        p.setMarginEnd(Ui.dp(a, end));
        p.topMargin = Ui.dp(a, top);
        p.bottomMargin = Ui.dp(a, bottom);
        return p;
    }

    static EditText input(Activity a, String hint, int type) {
        EditText e = new EditText(a);
        e.setHint(hint);
        e.setInputType(type);
        e.setTextSize(14);
        e.setTypeface(Ui.type(a, Ui.W_REGULAR));
        e.setTextColor(Ui.TEXT);
        e.setHintTextColor(Ui.MUTED);
        e.setBackground(null);
        e.setSingleLine(true);
        e.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        e.setTextDirection(View.TEXT_DIRECTION_ANY_RTL);
        e.setPadding(Ui.dp(a, 10), 0, Ui.dp(a, 10), 0);
        return e;
    }

    static TextView primary(Activity a, String label) {
        TextView v = Ui.text(a, label, 15.5f, Ui.WHITE, Ui.W_BOLD);
        v.setGravity(Gravity.CENTER);
        v.setMinHeight(Ui.dp(a, 52));
        v.setBackground(Ui.rippleOf(Ui.grad(a, 16, Ui.VIOLET, Ui.ACCENT, false)));
        return v;
    }

    /** Outline button with an icon. */
    static LinearLayout ghost(Activity a, int icon, String label, int color, Runnable click) {
        LinearLayout b = new LinearLayout(a);
        b.setGravity(Gravity.CENTER);
        b.setMinimumHeight(Ui.dp(a, 48));
        b.setBackground(Ui.rippleOf(Ui.box(a, 16, Ui.CARD, Ui.STROKE, 1)));
        b.addView(Ui.icon(a, icon, 18, color));
        TextView t = Ui.text(a, label, 13, color, Ui.W_MEDIUM);
        t.setPaddingRelative(Ui.dp(a, 8), 0, 0, 0);
        b.addView(t);
        Ui.click(b, click);
        return b;
    }

    /** Persian and Arabic digits to Latin ones. */
    static String latin(String s) {
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) {
            if (c >= '۰' && c <= '۹') b.append((char) ('0' + c - '۰'));
            else if (c >= '٠' && c <= '٩') b.append((char) ('0' + c - '٠'));
            else b.append(c);
        }
        return b.toString();
    }

    static void toast(Activity a, String s) {
        Toast.makeText(a, s, Toast.LENGTH_LONG).show();
    }
}
