package com.a2.a2dl;

import android.content.Context;

import androidx.appcompat.app.AppCompatDelegate;

/** Appearance: light, dark, or whatever the system says. Stored, applied before any screen exists. */
public final class Theme {

    public static final int LIGHT = 0;
    public static final int DARK = 1;
    public static final int SYSTEM = 2;

    private static final String PREF = "a2dl";
    private static final String KEY = "theme_mode";

    private Theme() {
    }

    public static int get(Context context) {
        try {
            return context.getSharedPreferences(PREF, Context.MODE_PRIVATE).getInt(KEY, SYSTEM);
        } catch (Throwable tr) {
            return SYSTEM;
        }
    }

    public static void set(Context context, int mode) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putInt(KEY, mode).apply();
        apply(mode);
    }

    public static void apply(Context context) {
        apply(get(context));
    }

    public static void apply(int mode) {
        int night = mode == LIGHT ? AppCompatDelegate.MODE_NIGHT_NO
                : mode == DARK ? AppCompatDelegate.MODE_NIGHT_YES
                : AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
        if (AppCompatDelegate.getDefaultNightMode() != night) {
            AppCompatDelegate.setDefaultNightMode(night);
        }
    }

    public static String label(Context context, int mode) {
        int res = mode == LIGHT ? R.string.theme_light
                : mode == DARK ? R.string.theme_dark : R.string.theme_system;
        return context.getString(res);
    }
}
