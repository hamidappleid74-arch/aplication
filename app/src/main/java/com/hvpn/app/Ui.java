package com.hvpn.app;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Shader;
import android.graphics.LinearGradient;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

/** Shared look: palette, fonts, rounded glass boxes, pills and Persian number formatting. */
final class Ui {
    static final int ACCENT = 0xFF5B4BF5, VIOLET = 0xFF8B3DFF, GREEN = 0xFF14B88A, MINT = 0xFF2EDC9A,
            TEAL = 0xFF1FC8C8, TEXT = 0xFF1B1F4B, MUTED = 0xFF7A7F9F, DIM = 0xFFB4B8CF, AMBER = 0xFFD98A12,
            RED = 0xFFE5484D, WHITE = 0xFFFFFFFF, CARD = 0xFFFFFFFF, STROKE = 0xFFE7E8F4,
            SOFT = 0xFFF0EFFE, SOFT_RED = 0xFFFDECEE;
    static final int W_REGULAR = 0, W_MEDIUM = 1, W_BOLD = 2;

    private Ui() {}

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static Typeface type(Context c, int weight) {
        int id = weight == W_BOLD ? R.font.vazirmatn_bold : weight == W_MEDIUM ? R.font.vazirmatn_medium : R.font.vazirmatn_regular;
        try {
            Typeface t = c.getResources().getFont(id);
            if (t != null) return t;
        } catch (Exception ignored) { }
        return Typeface.DEFAULT;
    }

    static TextView text(Context c, CharSequence s, float sp, int color) {
        return text(c, s, sp, color, W_REGULAR);
    }

    static TextView text(Context c, CharSequence s, float sp, int color, int weight) {
        TextView v = new TextView(c);
        v.setText(s);
        v.setTextSize(sp);
        v.setTextColor(color);
        v.setTypeface(type(c, weight));
        v.setIncludeFontPadding(false);
        return v;
    }

    static LinearLayout.LayoutParams wide() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    static LinearLayout.LayoutParams rowParams(float weight) {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight);
    }

    static LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    static GradientDrawable box(Context c, int radiusDp, int fill, int strokeColor, float strokeDp) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(fill);
        d.setCornerRadius(dp(c, radiusDp));
        if (strokeDp > 0) d.setStroke(dp(c, strokeDp), strokeColor);
        return d;
    }

    static GradientDrawable grad(Context c, int radiusDp, int start, int end, boolean vertical) {
        GradientDrawable d = new GradientDrawable(
                vertical ? GradientDrawable.Orientation.TOP_BOTTOM : GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{start, end});
        d.setShape(GradientDrawable.RECTANGLE);
        d.setCornerRadius(dp(c, radiusDp));
        return d;
    }

    static GradientDrawable oval(Context c, int fill, int strokeColor, float strokeDp) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(fill);
        if (strokeDp > 0) d.setStroke(dp(c, strokeDp), strokeColor);
        return d;
    }

    static Drawable press(Drawable d) {
        return new RippleDrawable(ColorStateList.valueOf(0x225B4BF5), d, null);
    }

    static GradientDrawable pressBox(Context c, int radiusDp, int fill, int strokeColor, float strokeDp) {
        return box(c, radiusDp, fill, strokeColor, strokeDp);
    }

    /** White card with a soft shadow. */
    static LinearLayout card(Context c, int padDp) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(c, padDp), dp(c, padDp), dp(c, padDp), dp(c, padDp));
        l.setBackground(box(c, 22, CARD, 0, 0));
        shadow(c, l);
        return l;
    }

    static void shadow(Context c, View v) {
        v.setElevation(dp(c, 5));
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            v.setOutlineAmbientShadowColor(0x665B4BF5);
            v.setOutlineSpotShadowColor(0x665B4BF5);
        }
    }

    /** Small translucent pill. */
    static TextView pill(Context c, CharSequence s, int textColor, int fill, int stroke) {
        TextView v = text(c, s, 11.5f, textColor, W_MEDIUM);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(c, 11), dp(c, 4), dp(c, 11), dp(c, 4));
        v.setBackground(box(c, 20, fill, stroke, 1));
        return v;
    }

    static final char[] FA = {'۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹'};

    static String fa(CharSequence s) {
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            b.append(ch >= '0' && ch <= '9' ? FA[ch - '0'] : ch);
        }
        return b.toString();
    }

    static String num(long n) {
        return fa(String.valueOf(n));
    }

    static String money(long toman) {
        String raw = String.valueOf(Math.abs(toman));
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < raw.length(); i++) {
            if (i > 0 && (raw.length() - i) % 3 == 0) b.append(',');
            b.append(raw.charAt(i));
        }
        return fa((toman < 0 ? "−" : "") + b);
    }

    /** 9.88 GB style volume text. */
    static String size(long bytes) {
        double gb = bytes / 1073741824.0;
        if (gb >= 1) return fa(String.format(Locale.US, "%.2f", gb)) + " گیگ";
        double mb = bytes / 1048576.0;
        if (mb >= 1) return fa(String.format(Locale.US, "%.0f", mb)) + " مگ";
        return fa(String.format(Locale.US, "%.0f", bytes / 1024.0)) + " کیلو";
    }

    static String sizeShort(long bytes) {
        double gb = bytes / 1073741824.0;
        if (gb >= 1) return fa(String.format(Locale.US, "%.1f", gb)) + " گیگ";
        double mb = bytes / 1048576.0;
        if (mb >= 1) return fa(String.format(Locale.US, "%.0f", mb)) + " مگ";
        return fa(String.format(Locale.US, "%.0f", bytes / 1024.0)) + " کیلو";
    }

    static String clock(long seconds) {
        long s = Math.max(0, seconds);
        return fa(String.format(Locale.US, "%02d:%02d:%02d", s % 86400 / 3600, s % 3600 / 60, s % 60));
    }

    private static final String[] J_MONTHS = {"فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
            "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند"};

    /** Day and time in Tehran, e.g. "۹ دی · ۱۴:۰۵". */
    static String date(long epochSeconds) {
        if (epochSeconds <= 0) return "";
        java.util.Calendar c = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Tehran"));
        c.setTimeInMillis(epochSeconds * 1000L);
        int gy = c.get(java.util.Calendar.YEAR), gm = c.get(java.util.Calendar.MONTH) + 1, gd = c.get(java.util.Calendar.DAY_OF_MONTH);
        int[] j = toJalali(gy, gm, gd);
        return fa(num(j[2]) + " " + J_MONTHS[j[1] - 1] + (j[0] == 1405 ? "" : " " + j[0]))
                + " · " + fa(String.format(Locale.US, "%02d:%02d", c.get(java.util.Calendar.HOUR_OF_DAY), c.get(java.util.Calendar.MINUTE)));
    }

    static int[] toJalali(int gy, int gm, int gd) {
        int[] gdm = {0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334};
        int gy2 = gm > 2 ? gy + 1 : gy;
        int days = 355666 + 365 * gy + (gy2 + 3) / 4 - (gy2 + 99) / 100 + (gy2 + 399) / 400 + gd + gdm[gm - 1];
        int jy = -1595 + 33 * (days / 12053);
        days %= 12053;
        jy += 4 * (days / 1461);
        days %= 1461;
        if (days > 365) {
            jy += (days - 1) / 365;
            days = (days - 1) % 365;
        }
        int jm, jd;
        if (days < 186) {
            jm = 1 + days / 31;
            jd = 1 + days % 31;
        } else {
            jm = 7 + (days - 186) / 30;
            jd = 1 + (days - 186) % 30;
        }
        return new int[]{jy, jm, jd};
    }

    /** Gives any view a white ripple on top of its current background. */
    static void click(View v, Runnable onClick) {
        v.setClickable(true);
        v.setOnClickListener(x -> onClick.run());
    }

    static void ripple(View v, Drawable idle) {
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x225B4BF5), idle, null));
    }

    static Drawable rippleOf(Drawable idle) {
        return new RippleDrawable(ColorStateList.valueOf(0x225B4BF5), idle, null);
    }

    static IconView icon(Context c, int kind, int sizeDp, int color) {
        IconView v = new IconView(c, kind, color, false);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
        return v;
    }

    /** Paints the text with a horizontal cyan to green gradient. */
    static void gradientText(TextView v, int start, int end) {
        v.post(() -> {
            Shader sh = new LinearGradient(0, 0, Math.max(1, v.getWidth()), 0, start, end, Shader.TileMode.CLAMP);
            v.getPaint().setShader(sh);
            v.invalidate();
        });
    }
}
