package com.mohamed8omara.a2dl;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Download history kept in SharedPreferences as JSON. */
public final class Store {

    public static final class Item {
        public String title = "";
        public String uri = "";
        public String quality = "";
        public String status = "";
        public long ts = 0L;
    }

    private static final String PREF = "a2dl";
    private static final String KEY_HISTORY = "history";
    private static final int MAX_ITEMS = 100;

    private Store() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public static void add(Context context, Item item) {
        List<Item> items = list(context);
        items.add(0, item);
        while (items.size() > MAX_ITEMS) {
            items.remove(items.size() - 1);
        }
        save(context, items);
    }

    public static List<Item> list(Context context) {
        List<Item> items = new ArrayList<>();
        String raw = prefs(context).getString(KEY_HISTORY, null);
        if (raw == null || raw.isEmpty()) return items;
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                Item item = new Item();
                item.title = o.optString("title", "");
                item.uri = o.optString("uri", "");
                item.quality = o.optString("quality", "");
                item.status = o.optString("status", "");
                item.ts = o.optLong("ts", 0L);
                items.add(item);
            }
        } catch (Exception ignored) {
        }
        return items;
    }

    public static void clear(Context context) {
        prefs(context).edit().remove(KEY_HISTORY).apply();
    }

    private static void save(Context context, List<Item> items) {
        JSONArray arr = new JSONArray();
        for (Item item : items) {
            JSONObject o = new JSONObject();
            try {
                o.put("title", item.title);
                o.put("uri", item.uri);
                o.put("quality", item.quality);
                o.put("status", item.status);
                o.put("ts", item.ts);
            } catch (Exception ignored) {
            }
            arr.put(o);
        }
        prefs(context).edit().putString(KEY_HISTORY, arr.toString()).apply();
    }
}
