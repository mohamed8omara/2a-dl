package com.a2.a2dl;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * The browser's open tabs, kept across restarts.
 *
 * <p>Only the address, the title and which one is in front are stored here. The page itself
 * stays in the WebView; when a tab comes back to the front it is reloaded at its address, which
 * is what the reference browser does too.
 */
public final class Tabs {

    private static final String PREF = "a2dl_tabs";
    private static final String KEY = "tabs";
    private static final String KEY_ACTIVE = "active";
    private static final int MAX = 20;

    public static final class Tab {
        public final String url;
        public final String title;

        public Tab(String url, String title) {
            this.url = url == null ? "" : url;
            this.title = title == null || title.trim().isEmpty() ? hostOf(this.url) : title;
        }

        public String host() {
            return hostOf(url);
        }
    }

    private Tabs() {
    }

    public static List<Tab> all(Context context) {
        List<Tab> tabs = new ArrayList<>();
        try {
            JSONArray array = new JSONArray(prefs(context).getString(KEY, "[]"));
            for (int i = 0; i < array.length(); i++) {
                JSONObject object = array.getJSONObject(i);
                tabs.add(new Tab(object.optString("url"), object.optString("title")));
            }
        } catch (Throwable ignored) {
        }
        return tabs;
    }

    public static int count(Context context) {
        return all(context).size();
    }

    public static int active(Context context) {
        int active = prefs(context).getInt(KEY_ACTIVE, 0);
        int size = count(context);
        if (size == 0) return -1;
        return active < 0 || active >= size ? size - 1 : active;
    }

    public static void setActive(Context context, int index) {
        prefs(context).edit().putInt(KEY_ACTIVE, Math.max(0, index)).apply();
    }

    /** Adds a tab in front and returns its index. */
    public static int open(Context context, String url, String title) {
        List<Tab> tabs = all(context);
        if (tabs.size() >= MAX) tabs.remove(0);
        tabs.add(new Tab(url, title));
        write(context, tabs);
        setActive(context, tabs.size() - 1);
        return tabs.size() - 1;
    }

    /** Updates the tab in front, so the sheet shows the page it is actually on. */
    public static void updateActive(Context context, String url, String title) {
        List<Tab> tabs = all(context);
        if (tabs.isEmpty()) {
            open(context, url, title);
            return;
        }
        int index = active(context);
        tabs.set(index, new Tab(url, title));
        write(context, tabs);
    }

    public static void close(Context context, int index) {
        List<Tab> tabs = all(context);
        if (index < 0 || index >= tabs.size()) return;
        tabs.remove(index);
        write(context, tabs);
        int active = active(context);
        if (active >= tabs.size()) setActive(context, Math.max(0, tabs.size() - 1));
    }

    public static void closeAll(Context context) {
        write(context, new ArrayList<Tab>());
        setActive(context, 0);
    }

    private static void write(Context context, List<Tab> tabs) {
        JSONArray array = new JSONArray();
        for (Tab tab : tabs) {
            JSONObject object = new JSONObject();
            try {
                object.put("url", tab.url);
                object.put("title", tab.title);
            } catch (Throwable ignored) {
            }
            array.put(object);
        }
        prefs(context).edit().putString(KEY, array.toString()).apply();
    }

    static String hostOf(String url) {
        if (url == null) return "";
        String value = url;
        int scheme = value.indexOf("://");
        if (scheme >= 0) value = value.substring(scheme + 3);
        int slash = value.indexOf('/');
        if (slash >= 0) value = value.substring(0, slash);
        if (value.startsWith("www.")) value = value.substring(4);
        return value;
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }
}
