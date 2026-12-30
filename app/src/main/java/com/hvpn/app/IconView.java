package com.hvpn.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** Small line icons drawn by hand so the app needs no icon library. */
final class IconView extends View {
    static final int HOME = 1, SERVERS = 2, CHART = 3, PROFILE = 4, BELL = 5, GEAR = 6, POWER = 7,
            CLOCK = 8, EXIT = 9, REFRESH = 10, EYE = 11, SHIELD = 12, WALLET = 13, ENTER = 14,
            PHONE = 15, LOCK = 16, KEY = 17, SIGNAL = 18, CHECK = 19, INFO = 20, CARD = 21, FINGER = 22,
            CART = 23, CHEVRON = 24;

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();
    private int kind;
    private boolean filled;
    private int color;

    IconView(Context c, int kind, int color, boolean filled) {
        super(c);
        this.kind = kind;
        this.color = color;
        this.filled = filled;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        setWillNotDraw(false);
    }

    void setKind(int kind) { this.kind = kind; invalidate(); }
    void setTint(int color) { this.color = color; invalidate(); }

    @Override protected void onDraw(Canvas cv) {
        float w = getWidth(), h = getHeight();
        float s = Math.min(w, h), cx = w / 2f, cy = h / 2f;
        float u = s / 24f;
        p.setColor(color);
        p.setStrokeWidth(Math.max(1.6f * u, 2f));
        p.setStyle(filled ? Paint.Style.FILL : Paint.Style.STROKE);
        path.reset();
        rect.setEmpty();
        switch (kind) {
            case HOME:
                path.moveTo(cx - 8 * u, cy + 1 * u); path.lineTo(cx - 8 * u, cy - 4 * u);
                path.lineTo(cx, cy - 10 * u); path.lineTo(cx + 8 * u, cy - 4 * u);
                path.lineTo(cx + 8 * u, cy + 1 * u); path.close();
                if (filled) cv.drawPath(path, p);
                else {
                    cv.drawPath(path, p);
                    cv.drawRoundRect(cx - 2.6f * u, cy - 1 * u, cx + 2.6f * u, cy + 8 * u, 1.2f * u, 1.2f * u, p);
                    cv.drawLine(cx - 8 * u, cy + 8.5f * u, cx + 8 * u, cy + 8.5f * u, p);
                }
                return;
            case SERVERS:
                for (int i = 0; i < 2; i++) {
                    float top = cy - 9 * u + i * 10 * u;
                    rect.set(cx - 9 * u, top, cx + 9 * u, top + 7 * u);
                    cv.drawRoundRect(rect, 2.4f * u, 2.4f * u, p);
                    if (filled && i == 0) cv.drawRoundRect(rect, 2.4f * u, 2.4f * u, p);
                    cv.drawCircle(cx - 5.5f * u, top + 3.5f * u, 1.1f * u, p);
                }
                return;
            case CHART:
                p.setStrokeWidth(Math.max(2.4f * u, 2f));
                cv.drawLine(cx - 7 * u, cy + 8 * u, cx - 7 * u, cy + 1 * u, p);
                cv.drawLine(cx, cy + 8 * u, cx, cy - 5 * u, p);
                cv.drawLine(cx + 7 * u, cy + 8 * u, cx + 7 * u, cy - 1 * u, p);
                return;
            case WALLET:
            case CARD:
                rect.set(cx - 9 * u, cy - 6.5f * u, cx + 9 * u, cy + 6.5f * u);
                cv.drawRoundRect(rect, 2.8f * u, 2.8f * u, p);
                cv.drawLine(cx - 9 * u, cy - 2 * u, cx + 9 * u, cy - 2 * u, p);
                cv.drawCircle(cx + 5 * u, cy + 2.5f * u, 1.2f * u, p);
                return;
            case PROFILE:
                cv.drawCircle(cx, cy - 4 * u, 4 * u, p);
                rect.set(cx - 8 * u, cy + 1 * u, cx + 8 * u, cy + 15 * u);
                cv.drawArc(rect, 200, 140, false, p);
                return;
            case BELL:
                path.moveTo(cx - 6 * u, cy + 4 * u);
                path.cubicTo(cx - 4 * u, cy + 2 * u, cx - 5 * u, cy - 8 * u, cx, cy - 8 * u);
                path.cubicTo(cx + 5 * u, cy - 8 * u, cx + 4 * u, cy + 2 * u, cx + 6 * u, cy + 4 * u);
                path.close();
                cv.drawPath(path, p);
                cv.drawLine(cx - 7 * u, cy + 4.5f * u, cx + 7 * u, cy + 4.5f * u, p);
                cv.drawArc(cx - 2 * u, cy + 5 * u, cx + 2 * u, cy + 9 * u, 0, 180, false, p);
                return;
            case GEAR:
                cv.drawCircle(cx, cy, 3.2f * u, p);
                cv.drawCircle(cx, cy, 7.4f * u, p);
                for (int i = 0; i < 8; i++) {
                    double a = Math.PI / 4 * i;
                    cv.drawLine(cx + (float) Math.cos(a) * 7.4f * u, cy + (float) Math.sin(a) * 7.4f * u,
                            cx + (float) Math.cos(a) * 9.6f * u, cy + (float) Math.sin(a) * 9.6f * u, p);
                }
                return;
            case POWER:
                cv.drawArc(cx - 7.5f * u, cy - 7.5f * u, cx + 7.5f * u, cy + 7.5f * u, -62, 304, false, p);
                cv.drawLine(cx, cy - 10 * u, cx, cy - 1 * u, p);
                return;
            case SHIELD:
                path.moveTo(cx, cy - 9.5f * u);
                path.lineTo(cx + 7.5f * u, cy - 6.5f * u);
                path.lineTo(cx + 7.5f * u, cy - 0.5f * u);
                path.cubicTo(cx + 7.5f * u, cy + 5 * u, cx + 4 * u, cy + 8.5f * u, cx, cy + 10 * u);
                path.cubicTo(cx - 4 * u, cy + 8.5f * u, cx - 7.5f * u, cy + 5 * u, cx - 7.5f * u, cy - 0.5f * u);
                path.lineTo(cx - 7.5f * u, cy - 6.5f * u); path.close();
                cv.drawPath(path, p);
                return;
            case CLOCK:
                cv.drawCircle(cx, cy, 8.2f * u, p);
                cv.drawLine(cx, cy - 5 * u, cx, cy, p);
                cv.drawLine(cx, cy, cx + 3.5f * u, cy + 2 * u, p);
                return;
            case EXIT:
                path.moveTo(cx + 1 * u, cy - 8 * u); path.lineTo(cx + 7.5f * u, cy - 8 * u);
                path.lineTo(cx + 7.5f * u, cy + 8 * u); path.lineTo(cx + 1 * u, cy + 8 * u);
                cv.drawPath(path, p);
                cv.drawLine(cx - 8 * u, cy, cx + 2.5f * u, cy, p);
                cv.drawLine(cx - 1 * u, cy - 3.5f * u, cx - 4.5f * u, cy, p);
                cv.drawLine(cx - 1 * u, cy + 3.5f * u, cx - 4.5f * u, cy, p);
                return;
            case ENTER:
                path.moveTo(cx - 8 * u, cy - 8 * u); path.lineTo(cx - 8 * u, cy + 8 * u);
                path.lineTo(cx - 1 * u, cy + 8 * u); path.lineTo(cx - 1 * u, cy - 8 * u);
                path.close(); cv.drawPath(path, p);
                cv.drawLine(cx - 3 * u, cy, cx + 7.5f * u, cy, p);
                cv.drawLine(cx + 4 * u, cy - 3.5f * u, cx + 8 * u, cy, p);
                cv.drawLine(cx + 4 * u, cy + 3.5f * u, cx + 8 * u, cy, p);
                return;
            case REFRESH:
                rect.set(cx - 7.5f * u, cy - 7.5f * u, cx + 7.5f * u, cy + 7.5f * u);
                cv.drawArc(rect, -50, 290, false, p);
                cv.drawLine(cx + 4.8f * u, cy - 0.8f * u, cx + 5.6f * u, cy - 4.6f * u, p);
                cv.drawLine(cx + 4.8f * u, cy - 0.8f * u, cx + 8.4f * u, cy - 1.4f * u, p);
                return;
            case EYE:
                path.moveTo(cx - 9 * u, cy);
                path.quadTo(cx, cy - 9 * u, cx + 9 * u, cy);
                path.quadTo(cx, cy + 9 * u, cx - 9 * u, cy);
                cv.drawPath(path, p);
                cv.drawCircle(cx, cy, 2.7f * u, p);
                return;
            case PHONE:
                rect.set(cx - 5.5f * u, cy - 9 * u, cx + 5.5f * u, cy + 9 * u);
                cv.drawRoundRect(rect, 2.6f * u, 2.6f * u, p);
                cv.drawLine(cx - 1.5f * u, cy + 6 * u, cx + 1.5f * u, cy + 6 * u, p);
                return;
            case LOCK:
                rect.set(cx - 6.5f * u, cy - 1 * u, cx + 6.5f * u, cy + 9 * u);
                cv.drawRoundRect(rect, 2.2f * u, 2.2f * u, p);
                cv.drawArc(cx - 4 * u, cy - 9 * u, cx + 4 * u, cy + 1 * u, 180, 180, false, p);
                cv.drawCircle(cx, cy + 4 * u, 1.3f * u, p);
                return;
            case KEY:
                cv.drawCircle(cx - 4 * u, cy - 1 * u, 3.6f * u, p);
                cv.drawLine(cx - 1 * u, cy + 2 * u, cx + 8 * u, cy + 8 * u, p);
                cv.drawLine(cx + 4 * u, cy + 5 * u, cx + 6.5f * u, cy + 3 * u, p);
                return;
            case SIGNAL:
                p.setStrokeWidth(Math.max(2.2f * u, 2f));
                cv.drawLine(cx - 7 * u, cy + 7 * u, cx - 7 * u, cy + 3 * u, p);
                cv.drawLine(cx - 2.3f * u, cy + 7 * u, cx - 2.3f * u, cy - 1 * u, p);
                cv.drawLine(cx + 2.3f * u, cy + 7 * u, cx + 2.3f * u, cy - 5 * u, p);
                cv.drawLine(cx + 7 * u, cy + 7 * u, cx + 7 * u, cy - 8 * u, p);
                return;
            case CHECK:
                cv.drawLine(cx - 6 * u, cy, cx - 2 * u, cy + 4 * u, p);
                cv.drawLine(cx - 2 * u, cy + 4 * u, cx + 6.5f * u, cy - 5 * u, p);
                return;
            case CART:
                path.moveTo(cx - 9.5f * u, cy - 7.5f * u); path.lineTo(cx - 6.5f * u, cy - 7.5f * u);
                path.lineTo(cx - 4 * u, cy + 4 * u); path.lineTo(cx + 6 * u, cy + 4 * u);
                path.lineTo(cx + 8.5f * u, cy - 4 * u); path.lineTo(cx - 5.6f * u, cy - 4 * u);
                cv.drawPath(path, p);
                cv.drawCircle(cx - 3 * u, cy + 8 * u, 1.2f * u, p);
                cv.drawCircle(cx + 5 * u, cy + 8 * u, 1.2f * u, p);
                return;
            case CHEVRON:
                cv.drawLine(cx + 3 * u, cy - 6 * u, cx - 3 * u, cy, p);
                cv.drawLine(cx - 3 * u, cy, cx + 3 * u, cy + 6 * u, p);
                return;
            case FINGER:
                for (int k = 0; k < 4; k++) {
                    float rr = (2 + 2.3f * k) * u;
                    cv.drawArc(cx - rr, cy - rr, cx + rr, cy + rr * 1.15f, 160 - k * 8, 240 + k * 6, false, p);
                }
                cv.drawLine(cx, cy, cx, cy + 4 * u, p);
                return;
            case INFO:
            default:
                cv.drawCircle(cx, cy, 8.4f * u, p);
                cv.drawLine(cx, cy - 2 * u, cx, cy + 5 * u, p);
                cv.drawCircle(cx, cy - 5.2f * u, 0.9f * u, p);
                return;
        }
    }
}

/** Flag-like rounded badge built from the country name inside the server title. */
final class FlagView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int top = 0xFF5B4BF5, mid = 0xFFFFFFFF, bottom = 0xFF1FC8C8;

    FlagView(Context c, String serverName) {
        super(c);
        String n = serverName == null ? "" : serverName;
        if (n.contains("آلمان") || n.contains("Germany")) { top = 0xFF1A1A1A; mid = 0xFFD62828; bottom = 0xFFF2C230; }
        else if (n.contains("فنلاند") || n.contains("Finland")) { nordic = true; }
        else if (n.contains("هلند") || n.contains("Netherlands")) { top = 0xFFD62828; mid = 0xFFFFFFFF; bottom = 0xFF2F5FA8; }
        else if (n.contains("فرانسه") || n.contains("France")) { top = 0xFF2F5FA8; mid = 0xFFFFFFFF; bottom = 0xFFD62828; }
        else if (n.contains("انگلیس") || n.contains("England") || n.contains("بریتانیا")) { top = 0xFF2F5FA8; mid = 0xFFFFFFFF; bottom = 0xFFD62828; }
        else if (n.contains("ترکیه") || n.contains("Turkey")) { top = 0xFFD62828; mid = 0xFFFFFFFF; bottom = 0xFFD62828; }
        else if (n.contains("امارات") || n.contains("UAE")) { top = 0xFF2F9F5A; mid = 0xFFFFFFFF; bottom = 0xFF1A1A1A; }
        else if (n.contains("ایران") || n.contains("Iran")) { top = 0xFF2F9F5A; mid = 0xFFFFFFFF; bottom = 0xFFD62828; }
        else if (n.contains("آمریکا") || n.contains("USA") || n.contains("United States")) { top = 0xFF2F5FA8; mid = 0xFFFFFFFF; bottom = 0xFFD62828; }
    }

    private final Path circle = new Path();
    private boolean nordic;

    @Override protected void onDraw(Canvas cv) {
        float w = getWidth(), h = getHeight();
        circle.reset();
        circle.addCircle(w / 2f, h / 2f, Math.min(w, h) / 2f, Path.Direction.CW);
        cv.save();
        cv.clipPath(circle);
        p.setColor(top); cv.drawRect(0, 0, w, h / 3f, p);
        p.setColor(mid); cv.drawRect(0, h / 3f, w, h * 2 / 3f, p);
        p.setColor(bottom); cv.drawRect(0, h * 2 / 3f, w, h, p);
        if (nordic) {
            p.setColor(0xFFFFFFFF); cv.drawRect(0, 0, w, h, p);
            p.setColor(0xFF0A4595);
            cv.drawRect(0, h * 0.39f, w, h * 0.61f, p);
            cv.drawRect(w * 0.28f, 0, w * 0.5f, h, p);
        }
        cv.restore();
    }
}
