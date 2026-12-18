package com.a2.a2dl;

import android.content.Context;

/** Optional subfolders under the save folder, one per kind of file. */
public final class Folders {

    public static final String VIDEO = "فيديو";
    public static final String AUDIO = "صوت";
    public static final String IMAGE = "صور";
    public static final String OTHER = "ملفات";

    private static final String PREF = "a2dl";
    private static final String KEY = "folders_by_type";

    private Folders() {
    }

    public static boolean byType(Context context) {
        return context.getApplicationContext()
                .getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .getBoolean(KEY, false);
    }

    public static void setByType(Context context, boolean value) {
        context.getApplicationContext()
                .getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY, value).apply();
    }

    /** The folder a finished file belongs in, by its mime type. */
    public static String forMime(String mime) {
        if (mime == null) return OTHER;
        if (mime.startsWith("video/")) return VIDEO;
        if (mime.startsWith("audio/")) return AUDIO;
        if (mime.startsWith("image/")) return IMAGE;
        return OTHER;
    }
}
