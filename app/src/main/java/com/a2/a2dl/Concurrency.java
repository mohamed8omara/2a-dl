package com.a2.a2dl;

import android.content.Context;

/** How many downloads may run at the same time. */
public final class Concurrency {

    private static final String PREF = "a2dl";
    private static final String KEY = "concurrent_downloads";

    public static final int[] CHOICES = {1, 2, 3};
    public static final int DEFAULT = 1;

    private Concurrency() {
    }

    public static int get(Context context) {
        int value = context.getApplicationContext()
                .getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .getInt(KEY, DEFAULT);
        if (value < 1) return 1;
        return Math.min(value, 3);
    }

    public static void set(Context context, int value) {
        int clamped = Math.max(1, Math.min(value, 3));
        context.getApplicationContext()
                .getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().putInt(KEY, clamped).apply();
    }

    public static String label(Context context, int value) {
        if (value <= 1) return context.getString(R.string.concurrency_one);
        if (value == 2) return context.getString(R.string.concurrency_two);
        return context.getString(R.string.concurrency_three);
    }
}
