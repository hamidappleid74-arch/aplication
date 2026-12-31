package com.hvpn.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.util.Log;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Asks the site for a newer APK in its download folder and offers it to the user. */
final class Update {
    private static boolean postponed;
    private static AlertDialog dialog;

    private Update() {}

    static void check(Activity a) {
        if (postponed) return;
        String base = a.getString(R.string.api_url).replace("api.php", "");
        new Thread(() -> {
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(base + "update.php").openConnection();
                c.setConnectTimeout(8000);
                c.setReadTimeout(8000);
                String body;
                try (BufferedReader in = new BufferedReader(
                        new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8))) {
                    body = in.readLine();
                }
                JSONObject r = new JSONObject(body);
                String version = r.getString("version"), file = r.getString("file");
                String current = a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName;
                if (!file.matches("Hvpn-v[0-9.]+\\.apk") || !newer(version, current)) return;
                a.runOnUiThread(() -> show(a, version, base + "download/" + file));
            } catch (Exception e) {
                Log.w("HVPN", "update check: " + e.getClass().getSimpleName());
            }
        }).start();
    }

    private static void show(Activity a, String version, String url) {
        if (a.isFinishing() || a.isDestroyed() || (dialog != null && dialog.isShowing())) return;
        dialog = new AlertDialog.Builder(a, android.R.style.Theme_Material_Light_Dialog_Alert)
                .setTitle("نسخهٔ جدید " + version)
                .setMessage("برای دریافت امکانات و رفع اشکال‌ها برنامه را به‌روز کنید.")
                .setPositiveButton("دانلود و نصب", (d, w) -> {
                    try {
                        a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                    } catch (Exception e) {
                        Screens.toast(a, "مرورگری برای دانلود پیدا نشد");
                    }
                })
                .setNegativeButton("بعداً", (d, w) -> postponed = true)
                .show();
    }

    static boolean newer(String a, String b) {
        String[] x = a.split("\\."), y = b.split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int p = i < x.length ? Integer.parseInt(x[i]) : 0;
            int q = i < y.length ? Integer.parseInt(y[i]) : 0;
            if (p != q) return p > q;
        }
        return false;
    }
}
