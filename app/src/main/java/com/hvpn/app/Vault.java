package com.hvpn.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import android.util.Log;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Preferences encrypted with a key that never leaves the Android keystore. */
final class Vault {
    private static final String ALIAS = "hvpn";
    private final SharedPreferences prefs;

    Vault(Context c) {
        prefs = c.getSharedPreferences("vault", Context.MODE_PRIVATE);
        // Configs typed in by hand in the old version are no longer used.
        c.getSharedPreferences("configs", Context.MODE_PRIVATE).edit().clear().apply();
    }

    String get(String name) {
        String v = prefs.getString(name, null);
        if (v == null) return null;
        try {
            byte[] data = Base64.decode(v, Base64.NO_WRAP);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, data, 0, 12));
            return new String(c.doFinal(data, 12, data.length - 12), StandardCharsets.UTF_8);
        } catch (Exception e) {
            Log.w("HVPN", "vault read failed", e);
            return null;
        }
    }

    void put(String name, String value) {
        if (value == null) {
            prefs.edit().remove(name).apply();
            return;
        }
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, key());
            byte[] iv = c.getIV(), enc = c.doFinal(value.getBytes(StandardCharsets.UTF_8));
            byte[] data = new byte[iv.length + enc.length];
            System.arraycopy(iv, 0, data, 0, iv.length);
            System.arraycopy(enc, 0, data, iv.length, enc.length);
            prefs.edit().putString(name, Base64.encodeToString(data, Base64.NO_WRAP)).apply();
        } catch (Exception e) {
            Log.w("HVPN", "vault write failed", e);
        }
    }

    private static SecretKey key() throws GeneralSecurityException, java.io.IOException {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        SecretKey key = (SecretKey) store.getKey(ALIAS, null);
        if (key != null) return key;
        KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder(ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build());
        return g.generateKey();
    }
}
