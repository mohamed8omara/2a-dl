package com.a2.a2dl;

import android.content.Context;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/** The cookies.txt file shared with yt-dlp for sites that need a signed-in session. */
public final class Cookies {

    public static final String FILE_NAME = "cookies.txt";

    private Cookies() {
    }

    public static File file(Context context) {
        return new File(context.getFilesDir(), FILE_NAME);
    }

    public static boolean exists(Context context) {
        File file = file(context);
        return file.isFile() && file.length() > 0;
    }

    public static long size(Context context) {
        File file = file(context);
        return file.isFile() ? file.length() : 0L;
    }

    /** Copies the picked document into app storage. Returns true when a usable file landed. */
    public static boolean importFrom(Context context, Uri uri) throws Exception {
        InputStream in = context.getContentResolver().openInputStream(uri);
        if (in == null) return false;
        File target = file(context);
        File temp = new File(target.getAbsolutePath() + ".tmp");
        try {
            OutputStream out = new FileOutputStream(temp);
            try {
                byte[] buffer = new byte[32 * 1024];
                int read;
                long total = 0;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                    total += read;
                    if (total > 8L * 1024 * 1024) throw new IllegalStateException("file too large");
                }
                out.flush();
            } finally {
                out.close();
            }
        } finally {
            try {
                in.close();
            } catch (Exception ignored) {
            }
        }
        if (temp.length() == 0) {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
            return false;
        }
        //noinspection ResultOfMethodCallIgnored
        target.delete();
        return temp.renameTo(target);
    }

    public static void clear(Context context) {
        //noinspection ResultOfMethodCallIgnored
        file(context).delete();
    }
}
