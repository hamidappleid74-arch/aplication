package com.hvpn.app;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Builds the full Xray config from a share link or JSON. Has no Android dependency. */
final class ConfigBuilder {
    static final String TUN_TAG = "hvpn-tun";
    private static final String DNS_TAG = "hvpn-dns";

    private ConfigBuilder() {}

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
        for (int i = 0; i < outs.length(); i++) {
            JSONObject o = outs.getJSONObject(i);
            modernize(o);
            // Traffic of untagged outbounds is not counted by Xray.
            if (o.optString("tag").isEmpty()) o.put("tag", "out-" + i);
        }
        outs.put(new JSONObject().put("tag", DNS_TAG).put("protocol", "dns"));

        // Local listeners are not needed: all traffic enters through the TUN.
        c.put("inbounds", new JSONArray().put(new JSONObject()
                .put("tag", TUN_TAG).put("port", 0).put("protocol", "tun")
                .put("settings", new JSONObject().put("name", "xray0").put("mtu", 1500))
                .put("sniffing", new JSONObject().put("enabled", true)
                        .put("destOverride", new JSONArray().put("http").put("tls").put("quic")))));
        c.put("log", new JSONObject().put("loglevel", "warning"));
        // Per-outbound counters, read by the service to measure usage.
        c.put("stats", new JSONObject());
        c.put("policy", new JSONObject().put("system", new JSONObject()
                .put("statsOutboundUplink", true).put("statsOutboundDownlink", true)));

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

    /**
     * Sums "tag,uplink|downlink,bytes;" records into {up, down}. Traffic that does not go
     * through the proxy (direct, block, DNS hand-off) is not counted.
     */
    static long[] usage(String stats) {
        long[] sum = new long[2];
        if (stats == null) return sum;
        for (String record : stats.split(";")) {
            String[] f = record.split(",");
            if (f.length != 3 || f[0].equals(DNS_TAG) || f[0].equals("direct") || f[0].equals("block"))
                continue;
            sum[f[1].equals("uplink") ? 0 : 1] += Long.parseLong(f[2]);
        }
        return sum;
    }

    private static void merge(JSONObject from, JSONObject to) throws JSONException {
        for (java.util.Iterator<String> it = from.keys(); it.hasNext(); ) {
            String k = it.next();
            to.put(k, from.get(k));
        }
    }
}
