package com.a2.a2dl;

import android.content.Context;
import android.util.Log;

import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLRequest;
import com.yausername.youtubedl_android.YoutubeDLResponse;

import java.io.File;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import kotlin.Unit;
import kotlin.jvm.functions.Function3;

/** Thin wrapper around the yt-dlp engine shipped by youtubedl-android. */
public final class Engine {

    private static final String TAG = "A2DL/Engine";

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

    /**
     * Cookies plus the two headers that make a signed-in download look like the browser that
     * signed in: the site's own Referer and the exact user agent the sign-in browser used.
     * Nothing is added for sites the cookies file has no entry for.
     */
    private static void addCookieOptions(Context context, YoutubeDLRequest request, String url) {
        if (!Cookies.exists(context)) return;
        request.addOption("--cookies", Cookies.file(context).getAbsolutePath());
        if (!Cookies.hasSite(context, url)) return;
        String agent = Cookies.userAgent(context, url);
        if (agent != null && !agent.isEmpty()) {
            request.addOption("--user-agent", agent);
        }
        String origin = Cookies.originOf(url);
        if (origin != null) {
            request.addOption("--referer", origin);
        }
    }

    public static boolean cancel(String processId) {
        try {
            return YoutubeDL.getInstance().destroyProcessById(processId);
        } catch (Throwable tr) {
            return false;
        }
    }

    /**
     * The videos of a playlist, without downloading anything: each one becomes a queue item of its
     * own, so the usual progress, resume, formats and scheduling apply to it.
     */
    public static List<QueueItem> playlistEntries(Context context, String url) throws Exception {
        YoutubeDLRequest request = new YoutubeDLRequest(url);
        request.addOption("--flat-playlist");
        request.addOption("--dump-single-json");
        request.addOption("--skip-download");
        request.addOption("--no-warnings");
        addCookieOptions(context, request, url);
        YoutubeDLResponse response = YoutubeDL.getInstance().execute(request, null, null);
        return parsePlaylist(response.getOut());
    }

    /** Flat playlist JSON to queue items. Kept separate so it can be tested without the engine. */
    static List<QueueItem> parsePlaylist(String json) throws Exception {
        List<QueueItem> out = new java.util.ArrayList<>();
        if (json == null || json.trim().isEmpty()) return out;
        org.json.JSONObject root = new org.json.JSONObject(json);
        org.json.JSONArray entries = root.optJSONArray("entries");
        if (entries == null) return out;
        for (int i = 0; i < entries.length(); i++) {
            org.json.JSONObject entry = entries.optJSONObject(i);
            if (entry == null) continue;
            String link = entry.optString("webpage_url", "");
            if (link.isEmpty()) link = entry.optString("url", "");
            String id = entry.optString("id", "");
            if (link.isEmpty() && !id.isEmpty()) {
                link = "https://www.youtube.com/watch?v=" + id;
            }
            if (link.isEmpty() || !link.startsWith("http")) continue;
            QueueItem item = new QueueItem();
            item.url = link;
            String title = entry.optString("title", "");
            item.title = title.isEmpty() ? link : title;
            item.kind = FormatSelector.KIND_VIDEO;
            item.quality = "best";
            item.container = "auto";
            item.codec = "auto";
            item.label = FormatSelector.label(item.kind, item.container, item.quality, item.codec);
            item.createdAt = System.currentTimeMillis();
            out.add(item);
        }
        return out;
    }

    /** Metadata only: title plus the raw JSON dump of the first item. */
    public static String dumpJson(Context context, String url) throws Exception {
        YoutubeDLRequest request = new YoutubeDLRequest(url);
        request.addOption("--dump-single-json");
        request.addOption("--no-playlist");
        request.addOption("--no-warnings");
        request.addOption("--continue");
        request.addOption("--retries", "10");
        request.addOption("--fragment-retries", "10");
        int connections = Connections.get(context);
        if (connections > 1) {
            request.addOption("--concurrent-fragments", String.valueOf(connections));
        }
        addCookieOptions(context, request, url);
        YoutubeDLResponse response = YoutubeDL.getInstance().execute(request, null, null);
        return response.getOut();
    }

    /** The video's own title, before anything downloads. Empty when the site gives none. */
    public static String realTitle(Context context, String url) throws Exception {
        YoutubeDLRequest request = new YoutubeDLRequest(url);
        request.addOption("--no-playlist");
        request.addOption("--no-warnings");
        request.addOption("--print", "%(title)s");
        addCookieOptions(context, request, url);
        YoutubeDLResponse response = YoutubeDL.getInstance().execute(request, null, null);
        String out = response.getOut();
        if (out == null) return "";
        for (String line : out.split("\n")) {
            String trimmed = line.trim();
            if (!trimmed.isEmpty() && !trimmed.startsWith("[")) return trimmed;
        }
        return "";
    }

    /** The audio codec of the best audio stream, so a lossless source is not re-encoded. */
    public static String bestAudioCodec(Context context, String url) throws Exception {
        YoutubeDLRequest request = new YoutubeDLRequest(url);
        request.addOption("--no-playlist");
        request.addOption("--no-warnings");
        request.addOption("-f", "ba/b");
        request.addOption("--print", "%(acodec)s");
        addCookieOptions(context, request, url);
        YoutubeDLResponse response = YoutubeDL.getInstance().execute(request, null, null);
        String out = response.getOut();
        if (out == null) return "";
        for (String line : out.split("\n")) {
            String trimmed = line.trim();
            if (!trimmed.isEmpty() && !trimmed.startsWith("[") && !"none".equals(trimmed)) return trimmed;
        }
        return "";
    }

    /** The direct media link for one format selection, without downloading anything. */
    public static String directUrl(Context context, String url, String formatSelector)
            throws Exception {
        YoutubeDLRequest request = new YoutubeDLRequest(url);
        request.addOption("--no-playlist");
        request.addOption("--no-warnings");
        request.addOption("--get-url");
        request.addOption("-f", formatSelector);
        addCookieOptions(context, request, url);
        YoutubeDLResponse response = YoutubeDL.getInstance().execute(request, null, null);
        String out = response.getOut();
        if (out == null) return "";
        for (String line : out.split("\n")) {
            String trimmed = line.trim();
            if (trimmed.startsWith("http")) return trimmed;
        }
        return "";
    }

    public static String download(Context context, String url, String formatSelector,
                                  List<String> extraArgs, File outDir, String processId,
                                  final Progress progress) throws Exception {
        YoutubeDLRequest request = new YoutubeDLRequest(url);
        request.addOption("--no-playlist");
        request.addOption("--newline");
        request.addOption("--no-mtime");
        request.addOption("--no-warnings");
        request.addOption("-o", new File(outDir, "%(title).100B.%(ext)s").getAbsolutePath());
        addCookieOptions(context, request, url);
        int limitKbps = Limits.get(context);
        String limitValue = Limits.ytdlpValue(limitKbps);
        if (limitValue != null) {
            request.addOption("--limit-rate", limitValue);
        }
        request.addOption("-f", formatSelector);
        if (extraArgs != null) {
            for (int i = 0; i < extraArgs.size(); i++) {
                String arg = extraArgs.get(i);
                if (arg.startsWith("--") && i + 1 < extraArgs.size() && !extraArgs.get(i + 1).startsWith("--")) {
                    request.addOption(arg, extraArgs.get(i + 1));
                    i++;
                } else {
                    request.addOption(arg);
                }
            }
        }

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
}
