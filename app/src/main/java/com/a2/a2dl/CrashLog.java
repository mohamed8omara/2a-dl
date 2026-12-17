package com.a2.a2dl;

import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Writes crash reports where the user can actually reach them:
 * Downloads/2A DL/crash-log.txt, plus a copy in the app's own files folder.
 */
public final class CrashLog {

    private static final String TAG = "A2DL/Crash";
    public static final String FILE_NAME = "crash-log.txt";
    public static final String FOLDER = "2A DL";
    private static final long MAX_BYTES = 256 * 1024;

    private CrashLog() {
    }

    public static String buildReport(Context context, String stage, Throwable error) {
        StringBuilder sb = new StringBuilder();
        sb.append("2A DL crash report\n");
        sb.append("time: ").append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date())).append('\n');
        sb.append("stage: ").append(stage).append('\n');
        sb.append("app: ").append(BuildConfig.VERSION_NAME)
                .append(" (").append(BuildConfig.APPLICATION_ID)
                .append(", versionCode ").append(BuildConfig.VERSION_CODE).append(")\n");
        sb.append("android: ").append(Build.VERSION.RELEASE)
                .append(" (API ").append(Build.VERSION.SDK_INT).append(")\n");
        sb.append("device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n');
        sb.append("abis: ").append(Build.SUPPORTED_ABIS == null ? "?" : String.join(",", Build.SUPPORTED_ABIS)).append('\n');
        sb.append("engine: ").append(Engine.engineVersion(context)).append('\n');
        if (error != null) {
            StringWriter writer = new StringWriter();
            error.printStackTrace(new PrintWriter(writer));
            sb.append("\n").append(Diag.scrub(writer.toString()));
        }
        sb.append("\n");
        return sb.toString();
    }

    /** Best effort: never throws. */
    public static void write(Context context, String stage, Throwable error) {
        String report = buildReport(context, stage, error);
        Diag.log(context, "crash: " + stage + " " + (error == null ? "" : error.getClass().getSimpleName()));
        writeToAppFiles(context, report);
        writeToDownloads(context, report);
    }

    private static void writeToAppFiles(Context context, String report) {
        try {
            File dir = context.getExternalFilesDir(null);
            if (dir == null) dir = context.getFilesDir();
            if (dir == null) return;
            File file = new File(dir, FILE_NAME);
            append(file, report);
        } catch (Throwable ignored) {
        }
    }

    private static void writeToDownloads(Context context, String report) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContentValues values = new ContentValues();
                values.put(MediaStore.MediaColumns.DISPLAY_NAME, FILE_NAME);
                values.put(MediaStore.MediaColumns.MIME_TYPE, "text/plain");
                values.put(MediaStore.MediaColumns.RELATIVE_PATH,
                        Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER);
                values.put(MediaStore.MediaColumns.IS_PENDING, 1);
                Uri target = context.getContentResolver()
                        .insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                if (target == null) return;
                OutputStream out = context.getContentResolver().openOutputStream(target);
                if (out != null) {
                    try {
                        out.write(report.getBytes());
                        out.flush();
                    } finally {
                        out.close();
                    }
                }
                ContentValues done = new ContentValues();
                done.put(MediaStore.MediaColumns.IS_PENDING, 0);
                context.getContentResolver().update(target, done, null, null);
            } else {
                File dir = new File(
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                        FOLDER);
                if (!dir.exists() && !dir.mkdirs()) return;
                append(new File(dir, FILE_NAME), report);
            }
        } catch (Throwable tr) {
            Log.e(TAG, "could not write crash log to Downloads", tr);
        }
    }

    private static void append(File file, String text) {
        try {
            if (file.exists() && file.length() > MAX_BYTES) {
                //noinspection ResultOfMethodCallIgnored
                file.delete();
            }
            FileOutputStream out = new FileOutputStream(file, true);
            try {
                out.write(text.getBytes());
                out.flush();
            } finally {
                out.close();
            }
        } catch (Throwable ignored) {
        }
    }
}
