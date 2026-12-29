package com.hvpn.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Saved configs, kept in the app's private storage. */
final class Store {
    private final SharedPreferences prefs;

    Store(Context c) { prefs = c.getSharedPreferences("hvpn", Context.MODE_PRIVATE); }

    List<ConfigBuilder.Item> all() {
        List<ConfigBuilder.Item> list = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs.getString("items", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                list.add(new ConfigBuilder.Item(o.getString("name"), o.getString("raw")));
            }
        } catch (JSONException ignored) { }
        return list;
    }

    void save(List<ConfigBuilder.Item> list, int selected) {
        JSONArray a = new JSONArray();
        try {
            for (ConfigBuilder.Item i : list)
                a.put(new JSONObject().put("name", i.name).put("raw", i.raw));
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
        prefs.edit().putString("items", a.toString()).putInt("selected", selected).apply();
    }

    int selectedIndex() { return prefs.getInt("selected", 0); }

    ConfigBuilder.Item selected() {
        List<ConfigBuilder.Item> l = all();
        int i = selectedIndex();
        return i >= 0 && i < l.size() ? l.get(i) : null;
    }
}
