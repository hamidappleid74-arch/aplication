package com.hvpn.app;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;

/** Buying, renewing and password recovery happen on the site; the app only opens its pages. */
final class Shop {
    private final Activity a;
    /** Set after opening the shop, so payments are checked when the user comes back. */
    boolean awaitingPayment;

    Shop(Activity a) {
        this.a = a;
    }

    void buy() {
        if (visit("account.php")) awaitingPayment = true;
    }

    void recover() {
        visit("recover.php");
    }

    /** The page sits next to api.php on the site. */
    private boolean visit(String page) {
        String api = a.getString(R.string.api_url);
        Uri url = Uri.parse(api.substring(0, api.lastIndexOf('/') + 1) + page);
        try {
            a.startActivity(new Intent(Intent.ACTION_VIEW, url));
            return true;
        } catch (Exception e) {
            Screens.toast(a, "مرورگری برای باز کردن سایت پیدا نشد");
            return false;
        }
    }
}
