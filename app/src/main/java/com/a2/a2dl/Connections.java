package com.a2.a2dl;

import android.content.Context;

/** How many parallel connections yt-dlp may use for fragments (HLS/DASH). */
public final class Connections {

    private static final String PREF = "a2dl";
    private static final String KEY = "connections";
    public static final int DEFAULT = 4;
    public static final int[] CHOICES = {1, 4, 8, 16};

    private Connections() {
    }

    public static int get(Context context) {
        int value = context.getApplicationContext()
                .getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .getInt(KEY, DEFAULT);
        if (value < 1) value = 1;
        if (value > 16) value = 16;
        return value;
    }

    public static void set(Context context, int value) {
        int clamped = Math.max(1, Math.min(16, value));
        context.getApplicationContext()
                .getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().putInt(KEY, clamped).apply();
    }
}
