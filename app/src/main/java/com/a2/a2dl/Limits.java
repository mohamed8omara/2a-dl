package com.a2.a2dl;

import android.content.Context;

import java.util.Locale;

/** Optional download speed cap, in kilobytes per second. Zero means no cap. */
public final class Limits {

    private static final String PREF = "a2dl";
    private static final String KEY = "limit_rate_kbps";

    /** Offered speeds in KB/s; 0 is unlimited. */
    public static final int[] CHOICES = {0, 512, 1024, 2048, 5120, 10240};

    private Limits() {
    }

    public static int get(Context context) {
        int value = context.getApplicationContext()
                .getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .getInt(KEY, 0);
        return value < 0 ? 0 : value;
    }

    public static void set(Context context, int kbps) {
        context.getApplicationContext()
                .getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().putInt(KEY, Math.max(0, kbps)).apply();
    }

    /** What yt-dlp's --limit-rate expects: "500K" or "2M". */
    public static String ytdlpValue(int kbps) {
        if (kbps <= 0) return null;
        if (kbps % 1024 == 0) return (kbps / 1024) + "M";
        return kbps + "K";
    }

    public static String label(int kbps) {
        if (kbps <= 0) return "بلا حدود";
        if (kbps % 1024 == 0) return (kbps / 1024) + " م.ب/ث";
        return String.format(Locale.US, "%.1f م.ب/ث", kbps / 1024.0);
    }
}
