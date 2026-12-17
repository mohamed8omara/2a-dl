package com.a2.a2dl;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Small rolling log of what the app tried to do, shown in Settings.
 * It exists so a "nothing happened" share can be explained without a debugger.
 */
public final class Diag {

    private static final String PREF = "a2dl_diag";
    private static final String KEY = "entries";
    private static final int MAX = 60;
    private static final SimpleDateFormat TIME = new SimpleDateFormat("dd/MM HH:mm:ss", Locale.US);

    private Diag() {
    }

    public static synchronized void log(Context context, String message) {
        try {
            SharedPreferences prefs = context.getApplicationContext()
                    .getSharedPreferences(PREF, Context.MODE_PRIVATE);
            List<String> entries = readRaw(prefs);
            String line = TIME.format(new Date()) + "  " + message;
            entries.add(0, line);
            while (entries.size() > MAX) entries.remove(entries.size() - 1);
            JSONArray array = new JSONArray();
            for (String entry : entries) array.put(entry);
            prefs.edit().putString(KEY, array.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    /**
     * A link as it may be logged: scheme, host and path only. Query strings and fragments carry
     * session tokens and signed media URLs, so they never reach the log or the diagnostics screen.
     */
    public static String link(String raw) {
        if (raw == null || raw.isEmpty()) return "?";
        try {
            java.net.URL url = new java.net.URL(raw);
            String host = url.getHost();
            if (host == null || host.isEmpty()) return "?";
            String path = url.getPath() == null ? "" : url.getPath();
            if (path.length() > 60) path = path.substring(0, 60) + "…";
            return url.getProtocol() + "://" + host + path;
        } catch (Throwable ignored) {
            return "?";
        }
    }

    /** Scrubs every URL's query string out of free text, for anything the user can share. */
    public static String scrub(String text) {
        if (text == null || text.isEmpty()) return "";
        return text.replaceAll("(https?://[^\\s?#\"']+)[?#][^\\s\"']*", "$1");
    }

    public static List<String> read(Context context) {
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREF, Context.MODE_PRIVATE);
        return readRaw(prefs);
    }

    public static void clear(Context context) {
        context.getApplicationContext()
                .getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().remove(KEY).apply();
    }

    private static List<String> readRaw(SharedPreferences prefs) {
        List<String> entries = new ArrayList<>();
        String raw = prefs.getString(KEY, null);
        if (raw == null || raw.isEmpty()) return entries;
        try {
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                String value = array.optString(i, null);
                if (value != null) entries.add(value);
            }
        } catch (Throwable ignored) {
        }
        return entries;
    }
}
