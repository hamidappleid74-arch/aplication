package com.hvpn.app;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Turns a share link into an Xray outbound object. Has no Android dependency. */
final class LinkParser {
    private LinkParser() {}

    static boolean isLink(String s) {
        String l = s.toLowerCase(Locale.ROOT);
        return l.startsWith("vless://") || l.startsWith("vmess://") || l.startsWith("trojan://")
                || l.startsWith("ss://") || l.startsWith("hysteria2://") || l.startsWith("hy2://");
    }

    /** The result has an extra "_name" key, which the caller must remove. */
    static JSONObject parse(String link) throws JSONException {
        link = link.trim();
        String scheme = link.substring(0, link.indexOf("://")).toLowerCase(Locale.ROOT);
        switch (scheme) {
            case "vmess": return vmess(link);
            case "ss": return shadowsocks(link);
            case "vless": return vless(new Parts(link));
            case "trojan": return trojan(new Parts(link));
            case "hysteria2":
            case "hy2": return hysteria2(new Parts(link));
            default: throw new IllegalArgumentException("نوع لینک پشتیبانی نمی‌شود: " + scheme);
        }
    }

    private static JSONObject vless(Parts p) throws JSONException {
        JSONObject s = server(p).put("id", need(p.user, "شناسهٔ کاربر"))
                .put("encryption", or(p.q("encryption"), "none"));
        if (!p.q("flow").isEmpty()) s.put("flow", p.q("flow"));
        return outbound("vless", s, stream(p, "none"), p.name());
    }

    private static JSONObject trojan(Parts p) throws JSONException {
        JSONObject s = server(p).put("password", need(p.user, "رمز"));
        return outbound("trojan", s, stream(p, "tls"), p.name());
    }

    private static JSONObject hysteria2(Parts p) throws JSONException {
        JSONObject s = server(p).put("version", 2);
        p.query.put("type", "hysteria");
        if (p.q("alpn").isEmpty()) p.query.put("alpn", "h3");
        if (p.q("pcs").isEmpty()) p.query.put("pcs", p.q("pinSHA256").replace(":", ""));
        JSONObject st = stream(p, "tls");
        st.put("hysteriaSettings", new JSONObject().put("version", 2).put("auth", p.user));
        String obfs = p.q("obfs");
        if ("salamander".equals(obfs)) {
            st.put("finalmask", new JSONObject().put("udp", new JSONArray().put(mask("salamander",
                    new JSONObject().put("password", p.q("obfs-password"))))));
        } else if (!obfs.isEmpty() && !"none".equals(obfs)) {
            throw new IllegalArgumentException("obfs پشتیبانی نمی‌شود: " + obfs);
        }
        return outbound("hysteria", s, st, p.name());
    }

    private static JSONObject vmess(String link) throws JSONException {
        String body = link.substring(8);
        if (body.contains("@")) {
            Parts p = new Parts(link);
            JSONObject s = server(p).put("id", need(p.user, "شناسهٔ کاربر"))
                    .put("security", or(p.q("encryption"), "auto"));
            return outbound("vmess", s, stream(p, "none"), p.name());
        }
        int hash = body.indexOf('#');
        JSONObject v = new JSONObject(b64(hash < 0 ? body : body.substring(0, hash)));
        Parts p = new Parts();
        p.host = v.optString("add").trim();
        p.port = port(v.optString("port"));
        String net = or(v.optString("net"), "tcp");
        p.query.put("type", net);
        p.query.put("security", or(v.optString("tls"), "none"));
        for (String k : new String[]{"sni", "fp", "alpn", "host", "path", "pcs", "vcn"})
            p.query.put(k, v.optString(k));
        String type = v.optString("type");
        p.query.put("headerType", type);
        if (net.equals("grpc")) {
            p.query.put("serviceName", v.optString("path"));
            p.query.put("authority", v.optString("host"));
            p.query.put("mode", type);
        } else if (net.equals("xhttp") || net.equals("splithttp")) {
            p.query.put("mode", type);
        } else if (net.equals("kcp") || net.equals("mkcp")) {
            p.query.put("seed", v.optString("path"));
        }
        JSONObject s = server(p).put("id", need(v.optString("id"), "شناسهٔ کاربر"))
                .put("security", or(v.optString("scy"), "auto"));
        return outbound("vmess", s, stream(p, "none"), or(v.optString("ps"), p.host));
    }

    private static JSONObject shadowsocks(String link) throws JSONException {
        String body = link.substring(5), frag = "";
        int hash = body.indexOf('#');
        if (hash >= 0) { frag = body.substring(hash); body = body.substring(0, hash); }
        if (!body.contains("@")) {
            int q = body.indexOf('?');
            body = b64(q < 0 ? body : body.substring(0, q));
            // The decoded form is not percent-encoded, so split it by hand.
            int at = body.lastIndexOf('@');
            if (at < 0) throw new IllegalArgumentException("لینک ss ناقص است");
            Parts p = new Parts("ss://x@" + body.substring(at + 1) + frag);
            return ss(p, body.substring(0, at));
        }
        Parts p = new Parts("ss://" + body + frag);
        if (!p.q("plugin").isEmpty())
            throw new IllegalArgumentException("کانفیگ ss با plugin در هستهٔ Xray پشتیبانی نمی‌شود");
        return ss(p, p.user.contains(":") ? p.user : b64(p.user));
    }

    private static JSONObject ss(Parts p, String cred) throws JSONException {
        int c = cred.indexOf(':');
        if (c <= 0) throw new IllegalArgumentException("رمز یا روش رمزنگاری ss مشخص نیست");
        JSONObject s = server(p).put("method", cred.substring(0, c).toLowerCase(Locale.ROOT))
                .put("password", cred.substring(c + 1));
        return outbound("shadowsocks", s, stream(p, "none"), p.name());
    }

    private static JSONObject stream(Parts p, String defaultSecurity) throws JSONException {
        String net = or(p.q("type"), "tcp").toLowerCase(Locale.ROOT);
        String host = p.q("host"), path = p.q("path"), header = p.q("headerType");
        JSONObject st = new JSONObject();
        switch (net) {
            case "tcp":
            case "raw":
                net = "raw";
                if (header.equals("http")) {
                    JSONObject req = new JSONObject()
                            .put("path", list(or(path, "/")));
                    if (!host.isEmpty()) req.put("headers", new JSONObject().put("Host", list(host)));
                    st.put("rawSettings", new JSONObject().put("header",
                            new JSONObject().put("type", "http").put("request", req)));
                }
                break;
            case "ws":
                st.put("wsSettings", new JSONObject().put("host", host).put("path", or(path, "/")));
                break;
            case "httpupgrade":
                st.put("httpupgradeSettings", new JSONObject().put("host", host).put("path", or(path, "/")));
                break;
            case "grpc":
                st.put("grpcSettings", new JSONObject().put("serviceName", p.q("serviceName"))
                        .put("authority", p.q("authority")).put("multiMode", "multi".equals(p.q("mode"))));
                break;
            case "xhttp":
            case "splithttp":
                net = "xhttp";
                JSONObject x = new JSONObject().put("host", host).put("path", or(path, "/"))
                        .put("mode", or(p.q("mode"), "auto"));
                if (!p.q("extra").isEmpty()) x.put("extra", new JSONObject(p.q("extra")));
                st.put("xhttpSettings", x);
                break;
            case "kcp":
            case "mkcp":
                net = "kcp";
                st.put("kcpSettings", new JSONObject());
                st.put("finalmask", new JSONObject().put("udp", kcpMasks(p.q("seed"), header, host)));
                break;
            case "hysteria":
                break;
            default:
                throw new IllegalArgumentException("نوع انتقال «" + net + "» در هستهٔ فعلی Xray پشتیبانی نمی‌شود");
        }
        st.put("network", net);
        if (!p.q("fm").isEmpty()) st.put("finalmask", new JSONObject(p.q("fm")));

        String sec = or(p.q("security"), defaultSecurity).toLowerCase(Locale.ROOT);
        st.put("security", sec);
        String sni = or(p.q("sni"), or(p.q("peer"), or(host.split(",")[0], p.host)));
        if (sec.equals("tls")) {
            JSONObject t = new JSONObject().put("serverName", sni);
            if (!net.equals("hysteria")) t.put("fingerprint", or(p.q("fp"), "chrome"));
            if (!p.q("alpn").isEmpty()) t.put("alpn", list(p.q("alpn")));
            if (!p.q("pcs").isEmpty()) t.put("pinnedPeerCertSha256", p.q("pcs"));
            if (!p.q("vcn").isEmpty()) t.put("verifyPeerCertByName", p.q("vcn"));
            if (!p.q("ech").isEmpty()) t.put("echConfigList", p.q("ech"));
            st.put("tlsSettings", t);
        } else if (sec.equals("reality")) {
            JSONObject r = new JSONObject().put("serverName", sni)
                    .put("fingerprint", or(p.q("fp"), "chrome"))
                    .put("password", need(p.q("pbk"), "کلید عمومی Reality"))
                    .put("shortId", p.q("sid")).put("spiderX", p.q("spx"));
            if (!p.q("pqv").isEmpty()) r.put("mldsa65Verify", p.q("pqv"));
            st.put("realitySettings", r);
        } else if (!sec.equals("none")) {
            throw new IllegalArgumentException("نوع امنیت پشتیبانی نمی‌شود: " + sec);
        }
        return st;
    }

    /** Current Xray moved the mKCP seed and header into finalmask. */
    static JSONArray kcpMasks(String seed, String header, String domain) throws JSONException {
        JSONArray a = new JSONArray();
        JSONObject first = new JSONObject();
        if (!seed.isEmpty()) first.put("value", seed);
        a.put(mask("mkcp-legacy", first));
        if (!header.isEmpty() && !header.equals("none")) {
            JSONObject h = new JSONObject().put("header", header.equals("wechat-video") ? "wechat" : header);
            if (header.equals("dns") && !domain.isEmpty()) h.put("value", domain);
            a.put(mask("mkcp-legacy", h));
        }
        return a;
    }

    private static JSONObject mask(String type, JSONObject settings) throws JSONException {
        return new JSONObject().put("type", type).put("settings", settings);
    }

    private static JSONObject server(Parts p) throws JSONException {
        return new JSONObject().put("address", need(p.host, "آدرس سرور")).put("port", p.port);
    }

    private static JSONObject outbound(String protocol, JSONObject settings, JSONObject stream, String name)
            throws JSONException {
        return new JSONObject().put("protocol", protocol).put("settings", settings)
                .put("streamSettings", stream).put("_name", name);
    }

    private static JSONArray list(String csv) {
        JSONArray a = new JSONArray();
        for (String s : csv.split(",")) if (!s.trim().isEmpty()) a.put(s.trim());
        return a;
    }

    static String or(String a, String b) { return a == null || a.isEmpty() ? b : a; }

    private static String need(String v, String what) {
        if (v == null || v.isEmpty()) throw new IllegalArgumentException(what + " در کانفیگ نیست");
        return v;
    }

    private static int port(String s) {
        try {
            int p = Integer.parseInt(s.trim());
            if (p > 0 && p < 65536) return p;
        } catch (NumberFormatException ignored) { }
        throw new IllegalArgumentException("پورت کانفیگ نامعتبر است");
    }

    static String b64(String s) {
        s = decode(s).replaceAll("\\s", "").replace('-', '+').replace('_', '/').replaceAll("=+$", "");
        return new String(Base64.getDecoder().decode(s), StandardCharsets.UTF_8);
    }

    /** Percent-decodes without turning '+' into a space. */
    static String decode(String s) {
        if (s.indexOf('%') < 0) return s;
        byte[] in = s.getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (int i = 0; i < in.length; i++) {
            if (in[i] == '%' && i + 2 < in.length) {
                int h = Character.digit(in[i + 1], 16), l = Character.digit(in[i + 2], 16);
                if (h >= 0 && l >= 0) { out.write(h * 16 + l); i += 2; continue; }
            }
            out.write(in[i]);
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    private static final class Parts {
        String user = "", host = "", fragment = "";
        int port;
        final Map<String, String> query = new HashMap<>();

        Parts() {}

        Parts(String link) {
            String s = link.substring(link.indexOf("://") + 3);
            int i = s.indexOf('#');
            if (i >= 0) { fragment = decode(s.substring(i + 1)); s = s.substring(0, i); }
            i = s.indexOf('?');
            if (i >= 0) {
                for (String kv : s.substring(i + 1).split("&")) {
                    int e = kv.indexOf('=');
                    if (e > 0) query.put(decode(kv.substring(0, e)), decode(kv.substring(e + 1)));
                }
                s = s.substring(0, i);
            }
            i = s.lastIndexOf('@');
            if (i >= 0) { user = decode(s.substring(0, i)); s = s.substring(i + 1); }
            i = s.indexOf('/');
            if (i >= 0) s = s.substring(0, i);
            i = s.lastIndexOf(':');
            if (i < 0 || i < s.lastIndexOf(']')) throw new IllegalArgumentException("پورت در لینک نیست");
            port = port(s.substring(i + 1));
            host = s.substring(0, i).replace("[", "").replace("]", "");
        }

        private static int port(String s) { return LinkParser.port(s); }

        String q(String k) { String v = query.get(k); return v == null ? "" : v; }

        String name() { return or(fragment.trim(), host + ":" + port); }
    }
}
