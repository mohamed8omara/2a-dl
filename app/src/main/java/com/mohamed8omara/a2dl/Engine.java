package com.mohamed8omara.a2dl;

import android.content.Context;
import android.util.Log;

import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLRequest;
import com.yausername.youtubedl_android.YoutubeDLResponse;

import java.io.File;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import kotlin.Unit;
import kotlin.jvm.functions.Function3;

/** Thin wrapper around the yt-dlp engine shipped by youtubedl-android. */
public final class Engine {

    private static final String TAG = "A2DL/Engine";

    public static final String Q_BEST = "best";
    public static final String Q_1080 = "1080";
    public static final String Q_720 = "720";
    public static final String Q_480 = "480";
    public static final String Q_M4A = "m4a";
    public static final String Q_MP3 = "mp3";

    public interface Progress {
        void onProgress(int percent, long etaSeconds, String line);
    }

    private static final AtomicBoolean STARTED = new AtomicBoolean(false);
    private static final CountDownLatch LATCH = new CountDownLatch(1);
    private static volatile boolean ready = false;
    private static volatile String initError = null;

    private Engine() {
    }

    public static void start(Context context) {
        if (!STARTED.compareAndSet(false, true)) return;
        final Context app = context.getApplicationContext();
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    YoutubeDL.getInstance().init(app);
                    ready = true;
                    Log.i(TAG, "engine ready");
                } catch (Throwable tr) {
                    initError = String.valueOf(tr.getMessage());
                    Log.e(TAG, "engine init failed", tr);
                } finally {
                    LATCH.countDown();
                }
            }
        }, "a2dl-engine-init");
        t.start();
    }

    public static boolean awaitReady(long seconds) {
        try {
            LATCH.await(seconds, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
        return ready;
    }

    public static String initError() {
        return initError;
    }

    public static String engineVersion(Context context) {
        try {
            String v = YoutubeDL.getInstance().versionName(context.getApplicationContext());
            if (v == null || v.isEmpty()) return null;
            return v;
        } catch (Throwable tr) {
            return null;
        }
    }

    public static boolean update(Context context) throws Exception {
        YoutubeDL.UpdateStatus status = YoutubeDL.getInstance().updateYoutubeDL(
                context.getApplicationContext(),
                YoutubeDL.UpdateChannel.STABLE.INSTANCE);
        return status == YoutubeDL.UpdateStatus.DONE;
    }

    public static boolean cancel(String processId) {
        try {
            return YoutubeDL.getInstance().destroyProcessById(processId);
        } catch (Throwable tr) {
            return false;
        }
    }

    public static String download(Context context, String url, String quality, File outDir,
                                  String processId, final Progress progress) throws Exception {
        YoutubeDLRequest request = new YoutubeDLRequest(url);
        request.addOption("--no-playlist");
        request.addOption("--newline");
        request.addOption("--no-mtime");
        request.addOption("--no-warnings");
        request.addOption("-o", new File(outDir, "%(title).120B [%(id)s].%(ext)s").getAbsolutePath());
        applyQuality(request, quality);

        Function3<Float, Long, String, Unit> callback = new Function3<Float, Long, String, Unit>() {
            @Override
            public Unit invoke(Float percent, Long eta, String line) {
                if (progress != null) {
                    int pct = percent == null ? -1 : Math.round(percent);
                    long etaSeconds = eta == null ? -1 : eta;
                    progress.onProgress(pct, etaSeconds, line == null ? "" : line);
                }
                return Unit.INSTANCE;
            }
        };

        YoutubeDLResponse response = YoutubeDL.getInstance().execute(request, processId, callback);
        return response.getOut();
    }

    private static boolean isAudio(String quality) {
        return Q_M4A.equals(quality) || Q_MP3.equals(quality);
    }

    private static void applyQuality(YoutubeDLRequest request, String quality) {
        if (Q_1080.equals(quality)) {
            request.addOption("-f", "bv*[height<=1080]+ba/b[height<=1080]/b");
        } else if (Q_720.equals(quality)) {
            request.addOption("-f", "bv*[height<=720]+ba/b[height<=720]/b");
        } else if (Q_480.equals(quality)) {
            request.addOption("-f", "bv*[height<=480]+ba/b[height<=480]/b");
        } else if (Q_M4A.equals(quality)) {
            request.addOption("-f", "ba[ext=m4a]/ba/b");
            request.addOption("--extract-audio");
            request.addOption("--audio-format", "m4a");
        } else if (Q_MP3.equals(quality)) {
            request.addOption("-f", "ba/b");
            request.addOption("--extract-audio");
            request.addOption("--audio-format", "mp3");
        } else {
            request.addOption("-f", "bv*+ba/b");
        }

        if (!isAudio(quality)) {
            request.addOption("--merge-output-format", "mp4");
        }
    }
}
