package com.a2.a2dl;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** What the in-app browser remembers: shortcuts, recent visits, history and bookmarks. */
public final class BrowserStore {

    private static final String PREF = "a2dl";
    private static final String KEY_SHORTCUTS = "b_shortcuts";
    private static final String KEY_RECENT = "b_recent";
    private static final String KEY_HISTORY = "b_history";
    private static final String KEY_BOOKMARKS = "b_bookmarks";
    private static final int RECENT_MAX = 12;
    private static final int HISTORY_MAX = 300;

    public static final class Entry {
        public final String title;
        public final String url;
        public final long at;

        Entry(String title, String url, long at) {
            this.title = title == null ? "" : title;
            this.url = url == null ? "" : url;
            this.at = at;
        }

        public String label() {
            return title.isEmpty() ? url : title;
        }
    }

    private BrowserStore() {
    }

    public static List<Entry> shortcuts(Context context) {
        return read(context, KEY_SHORTCUTS, 40);
    }

    /** The four sites the app starts with, once: if he removes them later they stay removed. */
    public static void ensureDefaults(Context context) {
        if (context.getApplicationContext().getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .getBoolean("shortcuts_seeded", false)) {
            return;
        }
        if (read(context, KEY_SHORTCUTS, 40).isEmpty()) {
            addShortcut(context, "يوتيوب", "https://www.youtube.com");
            addShortcut(context, "فيسبوك", "https://www.facebook.com");
            addShortcut(context, "تويتر", "https://x.com");
            addShortcut(context, "انستجرام", "https://www.instagram.com");
        }
        context.getApplicationContext().getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().putBoolean("shortcuts_seeded", true).apply();
    }

    /** Drops one address from both the recent list and the history. */
    public static void forget(Context context, String url) {
        remove(context, KEY_RECENT, url);
        remove(context, KEY_HISTORY, url);
    }

    public static void addShortcut(Context context, String title, String url) {
        if (url == null || url.isEmpty()) return;
        List<Entry> current = read(context, KEY_SHORTCUTS, 40);
        List<Entry> next = new ArrayList<>();
        next.add(new Entry(title, url, 0L));
        for (Entry entry : current) {
            // «https://www.youtube.com» and «https://www.youtube.com/» are the same site.
            if (!sameUrl(entry.url, url)) next.add(entry);
        }
        write(context, KEY_SHORTCUTS, next);
    }

    /** True when two addresses point at the same site, whatever the scheme, www or trailing slash. */
    static boolean sameUrl(String a, String b) {
        return clean(a).equals(clean(b));
    }

    private static String clean(String url) {
        if (url == null) return "";
        String value = url.trim().toLowerCase(java.util.Locale.US);
        while (value.endsWith("/")) value = value.substring(0, value.length() - 1);
        if (value.startsWith("https://")) value = value.substring(8);
        if (value.startsWith("http://")) value = value.substring(7);
        if (value.startsWith("www.")) value = value.substring(4);
        return value;
    }

    public static void removeShortcut(Context context, String url) {
        List<Entry> next = new ArrayList<>();
        for (Entry entry : read(context, KEY_SHORTCUTS, 40)) {
            if (!entry.url.equals(url)) next.add(entry);
        }
        write(context, KEY_SHORTCUTS, next);
    }

    public static List<Entry> recent(Context context) {
        return read(context, KEY_RECENT, RECENT_MAX);
    }

    public static List<Entry> history(Context context) {
        return read(context, KEY_HISTORY, HISTORY_MAX);
    }

    public static List<Entry> bookmarks(Context context) {
        return read(context, KEY_BOOKMARKS, 200);
    }

    public static boolean isBookmarked(Context context, String url) {
        for (Entry entry : bookmarks(context)) {
            if (entry.url.equals(url)) return true;
        }
        return false;
    }

    /** Records a visit: recent (deduplicated) and history. Skipped in private mode. */
    public static void visited(Context context, String title, String url) {
        if (url == null || url.isEmpty()) return;
        if (!url.startsWith("http")) return;
        long now = System.currentTimeMillis();

        List<Entry> recent = new ArrayList<>();
        recent.add(new Entry(title, url, now));
        for (Entry entry : read(context, KEY_RECENT, RECENT_MAX)) {
            if (!entry.url.equals(url)) recent.add(entry);
        }
        write(context, KEY_RECENT, trim(recent, RECENT_MAX));

        List<Entry> history = new ArrayList<>();
        history.add(0, new Entry(title, url, now));
        for (Entry entry : read(context, KEY_HISTORY, HISTORY_MAX)) {
            if (!entry.url.equals(url)) history.add(entry);
        }
        write(context, KEY_HISTORY, trim(history, HISTORY_MAX));
    }

    public static void toggleBookmark(Context context, String title, String url) {
        if (url == null || url.isEmpty()) return;
        List<Entry> next = new ArrayList<>();
        boolean removed = false;
        for (Entry entry : read(context, KEY_BOOKMARKS, 200)) {
            if (entry.url.equals(url)) {
                removed = true;
            } else {
                next.add(entry);
            }
        }
        if (!removed) next.add(0, new Entry(title, url, System.currentTimeMillis()));
        write(context, KEY_BOOKMARKS, next);
    }

    public static void remove(Context context, String key, String url) {
        List<Entry> next = new ArrayList<>();
        for (Entry entry : read(context, key, 300)) {
            if (!entry.url.equals(url)) next.add(entry);
        }
        write(context, key, next);
    }

    public static void clearHistory(Context context) {
        prefs(context).edit().remove(KEY_HISTORY).remove(KEY_RECENT).apply();
    }

    public static final String HISTORY_KEY = KEY_HISTORY;
    public static final String BOOKMARKS_KEY = KEY_BOOKMARKS;

    private static List<Entry> trim(List<Entry> values, int max) {
        if (values.size() <= max) return values;
        return new ArrayList<>(values.subList(0, max));
    }

    private static List<Entry> read(Context context, String key, int max) {
        List<Entry> out = new ArrayList<>();
        try {
            String raw = prefs(context).getString(key, "");
            if (raw == null || raw.isEmpty()) return out;
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length() && out.size() < max; i++) {
                JSONObject object = array.optJSONObject(i);
                if (object == null) continue;
                String url = object.optString("url", "");
                if (url.isEmpty()) continue;
                out.add(new Entry(object.optString("title", ""), url, object.optLong("at", 0L)));
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static void write(Context context, String key, List<Entry> values) {
        try {
            JSONArray array = new JSONArray();
            for (Entry entry : values) {
                JSONObject object = new JSONObject();
                object.put("title", entry.title);
                object.put("url", entry.url);
                object.put("at", entry.at);
                array.put(object);
            }
            prefs(context).edit().putString(key, array.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    private static android.content.SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }
}
