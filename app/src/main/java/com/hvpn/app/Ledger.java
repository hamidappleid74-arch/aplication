package com.hvpn.app;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Traffic counted on the phone. Each connection is a session with running totals; the server
 * adds only what is new, so sending the same report twice is harmless. No Android dependency.
 */
final class Ledger {
    /** session id -> [up, down, confirmed up, confirmed down] */
    private final JSONObject sessions;

    Ledger(String saved) {
        JSONObject o;
        try {
            o = new JSONObject(saved == null ? "{}" : saved);
        } catch (JSONException e) {
            o = new JSONObject();
        }
        sessions = o;
    }

    synchronized void add(String id, int server, long up, long down) throws JSONException {
        JSONArray a = sessions.optJSONArray(id);
        if (a == null) sessions.put(id, a = new JSONArray().put(0L).put(0L).put(0L).put(0L).put(server));
        a.put(0, a.getLong(0) + up).put(1, a.getLong(1) + down);
    }

    /** Bytes the server has not confirmed yet. */
    synchronized long pending() {
        long n = 0;
        for (Iterator<String> it = sessions.keys(); it.hasNext(); ) {
            JSONArray a = sessions.optJSONArray(it.next());
            n += a.optLong(0) - a.optLong(2) + a.optLong(1) - a.optLong(3);
        }
        return n;
    }

    /** The same for one server. */
    synchronized long pending(int server) {
        long n = 0;
        for (Iterator<String> it = sessions.keys(); it.hasNext(); ) {
            JSONArray a = sessions.optJSONArray(it.next());
            if (a.optInt(4) == server) n += a.optLong(0) - a.optLong(2) + a.optLong(1) - a.optLong(3);
        }
        return n;
    }

    synchronized JSONArray report() throws JSONException {
        JSONArray out = new JSONArray();
        for (Iterator<String> it = sessions.keys(); it.hasNext() && out.length() < 100; ) {
            String id = it.next();
            JSONArray a = sessions.getJSONArray(id);
            if (a.getLong(0) > a.getLong(2) || a.getLong(1) > a.getLong(3))
                out.put(new JSONObject().put("s", id).put("up", a.getLong(0)).put("down", a.getLong(1)).put("srv", a.optInt(4)));
        }
        return out;
    }

    /** Call after the server accepted a report. The running session is kept. */
    synchronized void confirm(JSONArray sent, String running) throws JSONException {
        for (int i = 0; i < sent.length(); i++) {
            JSONObject r = sent.getJSONObject(i);
            JSONArray a = sessions.optJSONArray(r.getString("s"));
            if (a != null) a.put(2, r.getLong("up")).put(3, r.getLong("down"));
        }
        List<String> done = new ArrayList<>();
        for (Iterator<String> it = sessions.keys(); it.hasNext(); ) {
            String id = it.next();
            JSONArray a = sessions.getJSONArray(id);
            if (!id.equals(running) && a.getLong(0) == a.getLong(2) && a.getLong(1) == a.getLong(3))
                done.add(id);
        }
        for (String id : done) sessions.remove(id);
    }

    @Override public synchronized String toString() {
        return sessions.toString();
    }
}
