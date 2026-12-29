package com.hvpn.app;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Imports user text and builds the full Xray config. Has no Android dependency. */
final class ConfigBuilder {
    static final String TUN_TAG = "hvpn-tun";
    private static final String DNS_TAG = "hvpn-dns";

    private ConfigBuilder() {}

    static final class Item {
        final String name, raw;
        Item(String name, String raw) { this.name = name; this.raw = raw; }
    }

    static final class ImportResult {
        final List<Item> items = new ArrayList<>();
        String error;
        /** True if a config asked to skip certificate checks, which Xray no longer allows. */
        boolean insecureIgnored;
    }

    /** Accepts links (one per line), a base64 list of links, or Xray JSON. */
    static ImportResult importText(String text) {
        ImportResult r = new ImportResult();
        text = text == null ? "" : text.replace("\uFEFF", "").trim();
        if (text.isEmpty()) { r.error = "متنی وارد نشده است"; return r; }
        if (text.startsWith("{") || text.startsWith("[")) {
            try {
                JSONArray all = text.startsWith("[") ? new JSONArray(text)
                        : new JSONArray().put(new JSONObject(text));
                for (int i = 0; i < all.length(); i++) {
                    JSONObject o = all.getJSONObject(i);
                    build(o.toString());
                    r.insecureIgnored |= o.toString().replace(" ", "").contains("\"allowInsecure\":true");
                    r.items.add(new Item(jsonName(o), o.toString()));
                }
            } catch (JSONException | IllegalArgumentException e) {
                r.error = "JSON نامعتبر است: " + e.getMessage();
            }
            return r;
        }
        if (!text.contains("://")) {
            try { text = LinkParser.b64(text); } catch (IllegalArgumentException ignored) { }
        }
        for (String line : text.split("[\\r\\n]+")) {
            line = line.trim();
            if (line.isEmpty()) continue;
            if (!LinkParser.isLink(line)) {
                if (r.error == null) r.error = "این متن کانفیگ شناخته‌شده‌ای نیست";
                continue;
            }
            try {
                r.items.add(new Item(LinkParser.parse(line).getString("_name"), line));
                String l = line.toLowerCase(java.util.Locale.ROOT);
                r.insecureIgnored |= l.contains("insecure=1") || l.contains("insecure=true");
            } catch (JSONException | IllegalArgumentException e) {
                r.error = "کانفیگ نامعتبر: " + e.getMessage();
            }
        }
        return r;
    }

    static String build(String raw) throws JSONException {
        JSONObject c;
        if (raw.trim().startsWith("{")) {
            c = new JSONObject(raw);
            if (!c.has("outbounds")) {
                if (!c.has("protocol")) throw new IllegalArgumentException("بخش outbounds پیدا نشد");
                c = new JSONObject().put("outbounds", new JSONArray().put(c));
            }
        } else {
            JSONObject out = LinkParser.parse(raw);
            out.remove("_name");
            out.put("tag", "proxy");
            c = new JSONObject().put("outbounds", new JSONArray().put(out));
        }
        JSONArray outs = c.getJSONArray("outbounds");
        if (outs.length() == 0) throw new IllegalArgumentException("بخش outbounds خالی است");
        for (int i = 0; i < outs.length(); i++) modernize(outs.getJSONObject(i));
        outs.put(new JSONObject().put("tag", DNS_TAG).put("protocol", "dns"));

        // Local listeners are not needed: all traffic enters through the TUN.
        c.put("inbounds", new JSONArray().put(new JSONObject()
                .put("tag", TUN_TAG).put("port", 0).put("protocol", "tun")
                .put("settings", new JSONObject().put("name", "xray0").put("mtu", 1500))
                .put("sniffing", new JSONObject().put("enabled", true)
                        .put("destOverride", new JSONArray().put("http").put("tls").put("quic")))));
        c.put("log", new JSONObject().put("loglevel", "warning"));

        JSONObject dns = c.optJSONObject("dns");
        if (dns == null) dns = new JSONObject();
        JSONArray servers = dns.optJSONArray("servers");
        if (servers == null || servers.length() == 0)
            dns.put("servers", new JSONArray().put("https://1.1.1.1/dns-query").put("https://8.8.8.8/dns-query"));
        // The TUN is IPv4-only; Android blocks IPv6 while it is up.
        if (!dns.has("queryStrategy")) dns.put("queryStrategy", "UseIPv4");
        c.put("dns", dns);

        JSONObject routing = c.optJSONObject("routing");
        if (routing == null) routing = new JSONObject();
        JSONArray rules = new JSONArray().put(new JSONObject().put("type", "field")
                .put("inboundTag", new JSONArray().put(TUN_TAG)).put("port", "53").put("outboundTag", DNS_TAG));
        JSONArray old = routing.optJSONArray("rules");
        if (old != null) for (int i = 0; i < old.length(); i++) rules.put(old.get(i));
        routing.put("rules", rules);
        c.put("routing", routing);
        return c.toString();
    }

    /** Rewrites formats that current Xray rejects or silently ignores. */
    private static void modernize(JSONObject out) throws JSONException {
        JSONObject s = out.optJSONObject("settings");
        if (s != null) {
            JSONArray vnext = s.optJSONArray("vnext");
            if (vnext != null && vnext.length() > 0) {
                JSONObject v = vnext.getJSONObject(0);
                JSONObject u = v.getJSONArray("users").getJSONObject(0);
                merge(u, s);
                s.put("address", v.get("address")).put("port", v.get("port"));
                s.remove("vnext");
            }
            String protocol = out.optString("protocol");
            JSONArray servers = s.optJSONArray("servers");
            if (servers != null && servers.length() > 0
                    && (protocol.equals("trojan") || protocol.equals("shadowsocks"))) {
                merge(servers.getJSONObject(0), s);
                s.remove("servers");
            }
        }
        JSONObject st = out.optJSONObject("streamSettings");
        if (st == null) return;
        JSONObject tls = st.optJSONObject("tlsSettings");
        if (tls != null) tls.remove("allowInsecure");
        JSONObject kcp = st.optJSONObject("kcpSettings");
        if (kcp != null && !st.has("finalmask")) {
            JSONObject h = kcp.optJSONObject("header");
            st.put("finalmask", new JSONObject().put("udp", LinkParser.kcpMasks(kcp.optString("seed"),
                    h == null ? "" : h.optString("type"), h == null ? "" : h.optString("domain"))));
            kcp.remove("header");
            kcp.remove("seed");
        }
    }

    private static void merge(JSONObject from, JSONObject to) throws JSONException {
        for (java.util.Iterator<String> it = from.keys(); it.hasNext(); ) {
            String k = it.next();
            to.put(k, from.get(k));
        }
    }

    private static String jsonName(JSONObject o) {
        String n = o.optString("remarks", o.optString("_name"));
        if (!n.isEmpty()) return n;
        JSONArray outs = o.optJSONArray("outbounds");
        JSONObject first = outs == null ? o : outs.optJSONObject(0);
        return "JSON · " + (first == null ? "" : first.optString("protocol"));
    }
}
