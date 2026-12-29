package com.hvpn.app;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.SecureRandom;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Talks to the site. On top of HTTPS every request is encrypted with a fresh AES key that only
 * the holder of the server's private key can open, so an installed rogue certificate is not
 * enough to read or forge traffic. Has no Android dependency.
 */
final class Api {
    private Api() {}

    static JSONObject post(String url, String publicKey, JSONObject request)
            throws IOException, GeneralSecurityException, JSONException {
        URL u = new URL(url);
        // Plain HTTP is accepted only for tests on this machine.
        if (!u.getProtocol().equals("https") && !u.getHost().equals("127.0.0.1"))
            throw new IOException("HTTPS required");

        SecureRandom random = new SecureRandom();
        byte[] key = new byte[32], iv = new byte[12];
        random.nextBytes(key);
        random.nextBytes(iv);
        Cipher rsa = Cipher.getInstance("RSA/ECB/OAEPWithSHA-1AndMGF1Padding");
        rsa.init(Cipher.ENCRYPT_MODE, KeyFactory.getInstance("RSA").generatePublic(
                new X509EncodedKeySpec(Base64.getMimeDecoder().decode(publicKey))));
        Base64.Encoder b64 = Base64.getEncoder();
        byte[] body = new JSONObject()
                .put("k", b64.encodeToString(rsa.doFinal(key)))
                .put("iv", b64.encodeToString(iv))
                .put("d", b64.encodeToString(aes(Cipher.ENCRYPT_MODE, key, iv, "req",
                        request.toString().getBytes(StandardCharsets.UTF_8))))
                .toString().getBytes(StandardCharsets.UTF_8);

        HttpURLConnection c = (HttpURLConnection) u.openConnection();
        try {
            c.setConnectTimeout(8000);
            c.setReadTimeout(12000);
            c.setInstanceFollowRedirects(false);
            c.setRequestMethod("POST");
            c.setRequestProperty("Content-Type", "application/json");
            c.setDoOutput(true);
            try (OutputStream out = c.getOutputStream()) {
                out.write(body);
            }
            if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
            JSONObject env = new JSONObject(read(c.getInputStream()));
            byte[] plain = aes(Cipher.DECRYPT_MODE, key,
                    Base64.getDecoder().decode(env.getString("iv")), "res",
                    Base64.getDecoder().decode(env.getString("d")));
            return new JSONObject(new String(plain, StandardCharsets.UTF_8));
        } finally {
            c.disconnect();
        }
    }

    private static byte[] aes(int mode, byte[] key, byte[] iv, String direction, byte[] data)
            throws GeneralSecurityException {
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
        c.updateAAD(direction.getBytes(StandardCharsets.US_ASCII));
        return c.doFinal(data);
    }

    private static String read(InputStream in) throws IOException {
        try (InputStream i = in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = i.read(buf)) > 0; ) {
                out.write(buf, 0, n);
                if (out.size() > 4_000_000) throw new IOException("response too large");
            }
            return out.toString("UTF-8");
        }
    }
}
