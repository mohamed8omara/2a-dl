package com.a2.a2dl;

import android.content.ContentValues;
import android.content.Context;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Locale;

/** Moves a finished download into the public Downloads folder. */
public final class Media {

    public static final String SUBFOLDER = "2A DL";

    private Media() {
    }

    public static String mimeOf(String name) {
        String lower = name.toLowerCase(Locale.US);
        if (lower.endsWith(".mp4") || lower.endsWith(".m4v")) return "video/mp4";
        if (lower.endsWith(".webm")) return "video/webm";
        if (lower.endsWith(".mkv")) return "video/x-matroska";
        if (lower.endsWith(".m4a")) return "audio/mp4";
        if (lower.endsWith(".mp3")) return "audio/mpeg";
        if (lower.endsWith(".opus")) return "audio/opus";
        if (lower.endsWith(".ogg")) return "audio/ogg";
        if (lower.endsWith(".flac")) return "audio/flac";
        if (lower.endsWith(".wav")) return "audio/wav";
        return "application/octet-stream";
    }

    /** «2A DL», or «2A DL/فيديو» and so on when the user asked for a folder per type. */
    static String subfolder(Context context, String mime) {
        if (!Folders.byType(context)) return SUBFOLDER;
        return SUBFOLDER + "/" + Folders.forMime(mime);
    }

    public static boolean isAudioFile(String name) {
        return mimeOf(name).startsWith("audio/");
    }

    public static Uri save(Context context, File source) throws IOException {
        String name = source.getName();
        String mime = mimeOf(name);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            values.put(MediaStore.MediaColumns.MIME_TYPE, mime);
            values.put(MediaStore.MediaColumns.RELATIVE_PATH,
                    Environment.DIRECTORY_DOWNLOADS + "/" + subfolder(context, mime));
            values.put(MediaStore.MediaColumns.IS_PENDING, 1);
            Uri target = context.getContentResolver()
                    .insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
            if (target == null) throw new IOException("could not create file in Downloads");
            OutputStream out = null;
            try {
                out = context.getContentResolver().openOutputStream(target);
                if (out == null) throw new IOException("could not open Downloads file");
                copy(source, out);
            } finally {
                if (out != null) {
                    try {
                        out.close();
                    } catch (IOException ignored) {
                    }
                }
            }
            ContentValues done = new ContentValues();
            done.put(MediaStore.MediaColumns.IS_PENDING, 0);
            context.getContentResolver().update(target, done, null, null);
            return target;
        }

        File dir = new File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                subfolder(context, mime));
        if (!dir.exists() && !dir.mkdirs()) throw new IOException("could not create Downloads folder");
        File dest = new File(dir, name);
        InputStream in = null;
        OutputStream out = null;
        try {
            in = new FileInputStream(source);
            out = new FileOutputStream(dest);
            copy(in, out);
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (IOException ignored) {
                }
            }
            if (out != null) {
                try {
                    out.close();
                } catch (IOException ignored) {
                }
            }
        }
        MediaScannerConnection.scanFile(context,
                new String[]{dest.getAbsolutePath()},
                new String[]{mime},
                null);
        return Uri.fromFile(dest);
    }

    private static void copy(File source, OutputStream out) throws IOException {
        InputStream in = new FileInputStream(source);
        try {
            copy(in, out);
        } finally {
            try {
                in.close();
            } catch (IOException ignored) {
            }
        }
    }

    private static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buffer = new byte[64 * 1024];
        int read;
        while ((read = in.read(buffer)) != -1) {
            out.write(buffer, 0, read);
        }
        out.flush();
    }
}
