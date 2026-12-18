package com.a2.a2dl;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;

import com.yausername.youtubedl_android.YoutubeDL;

import java.io.File;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Runs the download queue, up to the number of downloads the user allows at once, and keeps one
 * summary notification in sync.
 *
 * <p>The queue states follow YTDLnis (deniscerri/ytdlnis, GPL-3.0), {@code util/DownloadQueueUtil.kt}
 * at 1.9.1.1. This implementation is written for 2A DL.
 */
public class QueueService extends Service {

    public static final String ACTION_RUN = "com.a2.a2dl.RUN";
    public static final String ACTION_CANCEL = "com.a2.a2dl.CANCEL";
    public static final String ACTION_PAUSE = "com.a2.a2dl.PAUSE";
    public static final String ACTION_RETRY = "com.a2.a2dl.RETRY";
    public static final String EXTRA_ID = "id";

    private static final String TAG = "A2DL/Queue";
    private static final int NOTIF_ID = 2001;

    /** One item being downloaded right now. Several of these can exist at once. */
    private static final class Run {
        final long id;
        final String title;
        volatile String process;
        final long queueId;
        volatile int percent = -1;
        volatile String speed = "";
        volatile String eta = "";

        Run(long id, String title, long queueId) {
            this.id = id;
            this.title = title;
            this.queueId = queueId;
        }
    }

    private final AtomicBoolean looping = new AtomicBoolean(false);
    private final ConcurrentHashMap<Long, Run> runs = new ConcurrentHashMap<>();
    private long lastNotifyAt = 0L;
    private QueueDb db;

    public static void enqueue(Context context, QueueItem item) {
        QueueDb db = new QueueDb(context);
        long id = db.insert(item);
        Diag.log(context, "queue: enqueued #" + id + " " + item.formatArgs());
        start(context);
        QueueBus.notifyChanged();
    }

    public static void start(Context context) {
        Intent intent = new Intent(context, QueueService.class).setAction(ACTION_RUN);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent);
        } else {
            context.startService(intent);
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        db = new QueueDb(this);
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null || intent.getAction() == null
                ? ACTION_RUN : intent.getAction();
        long id = intent == null ? -1L : intent.getLongExtra(EXTRA_ID, -1L);

        if (ACTION_CANCEL.equals(action)) {
            stopItem(id, QueueItem.STATUS_CANCELED);
            return START_NOT_STICKY;
        }
        if (ACTION_PAUSE.equals(action)) {
            stopItem(id, QueueItem.STATUS_PAUSED);
            return START_NOT_STICKY;
        }
        if (ACTION_RETRY.equals(action)) {
            // A manual retry means now, even if the item was scheduled for later.
            db.setScheduledAt(id, 0L);
            db.setStatus(id, QueueItem.STATUS_QUEUED);
            QueueBus.notifyChanged();
            start(this);
            return START_NOT_STICKY;
        }

        if (looping.get()) {
            updateNotification();
            return START_STICKY;
        }

        db.markStaleInterrupted();
        int waiting = db.countByStatus(QueueItem.STATUS_QUEUED);
        startForeground(NOTIF_ID, buildNotification(getString(R.string.preparing), -1, waiting));
        runLoop();
        return START_STICKY;
    }

    private void stopItem(long id, String status) {
        if (id < 0) return;
        db.setStatus(id, status);
        Run run = runs.get(id);
        if (run != null && run.process != null) {
            Engine.cancel(run.process);
        }
        if (QueueItem.STATUS_CANCELED.equals(status)) {
            deleteRecursive(new File(new File(getCacheDir(), "dl"), String.valueOf(id)));
        }
        QueueBus.notifyChanged();
        updateNotification();
    }

    /** Starts due items until the user's limit is reached, then keeps the loop alive while any run. */
    private void runLoop() {
        if (!looping.compareAndSet(false, true)) return;
        Thread dispatcher = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    while (true) {
                        long now = System.currentTimeMillis();
                        for (Queues queue : db.queues()) {
                            // A queue with a start time waits for it, and nothing starts early.
                            if (!queue.startsNow()) continue;
                            if (queue.wifiOnly && !NetRules.onWifi(QueueService.this)) {
                                int held = db.markWaitingNetwork(queue.id);
                                if (held > 0) {
                                    Diag.log(QueueService.this,
                                            "queue: holding " + held + " for Wi-Fi in #" + queue.id);
                                    QueueBus.notifyChanged();
                                }
                                continue;
                            }
                            while (runningIn(queue.id) < Math.max(1, queue.concurrency)) {
                                QueueItem next = db.nextDue(now, queue.id);
                                if (next == null) break;
                                startItem(next);
                            }
                        }
                        if (runs.isEmpty()) break;
                        try {
                            Thread.sleep(400);
                        } catch (InterruptedException interrupted) {
                            break;
                        }
                    }
                } finally {
                    looping.set(false);
                    QueueBus.notifyChanged();
                    // Anything scheduled for later keeps its own wake-up.
                    Scheduler.ensure(QueueService.this);
                    stopForegroundCompat();
                    stopSelf();
                }
            }
        }, "a2dl-dispatch");
        dispatcher.start();
    }

    private int runningIn(long queueId) {
        int count = 0;
        for (Run run : runs.values()) {
            if (run.queueId == queueId) count++;
        }
        return count;
    }

    private void startItem(final QueueItem item) {
        String title = item.title == null || item.title.isEmpty() ? item.url : item.title;
        final Run run = new Run(item.id, title, item.queueId <= 0 ? 1 : item.queueId);
        runs.put(item.id, run);
        db.setStatus(item.id, QueueItem.STATUS_ACTIVE);
        QueueBus.notifyChanged();
        updateNotification();
        Thread worker = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    process(item, run);
                } finally {
                    runs.remove(item.id);
                    QueueBus.notifyChanged();
                    updateNotification();
                }
            }
        }, "a2dl-item-" + item.id);
        worker.start();
    }

    private void process(final QueueItem item, final Run run) {
        db.setStatus(item.id, QueueItem.STATUS_ACTIVE);

        // One stable folder per item: yt-dlp's .part files live here and are what a
        // resume continues from, so it is only deleted after the file is published.
        final File tmp = new File(new File(getCacheDir(), "dl"), String.valueOf(item.id));
        if (!tmp.exists() && !tmp.mkdirs()) {
            db.setError(item.id, "cannot create temp folder");
            QueueBus.notifyChanged();
            return;
        }

        Diag.log(this, "queue: start #" + item.id + " " + item.formatArgs());
        if (item.needsRealTitle()) {
            try {
                String real = Engine.realTitle(this, item.url);
                if (!real.isEmpty()) {
                    item.title = real;
                    db.setTitle(item.id, real);
                    QueueBus.notifyChanged();
                    updateNotification();
                    Diag.log(this, "queue: title resolved for #" + item.id);
                }
            } catch (Throwable tr) {
                Diag.log(this, "queue: title failed: " + tr.getClass().getSimpleName());
            }
        }
        if (FormatSelector.KIND_AUDIO.equals(item.kind)
                && FormatSelector.AUDIO_KEEP.equals(item.container)) {
            try {
                String codec = Engine.bestAudioCodec(this, item.url);
                String resolved = FormatSelector.resolveAudioFormat(FormatSelector.AUDIO_KEEP, codec);
                item.container = resolved;
                String label = FormatSelector.label(item.kind, resolved, item.quality, item.codec);
                db.setFormat(item.id, resolved, label);
                Diag.log(this, "queue: audio format for #" + item.id + " = " + resolved
                        + " (source " + codec + ")");
            } catch (Throwable tr) {
                item.container = "m4a";
                Diag.log(this, "queue: audio format lookup failed: " + tr.getClass().getSimpleName());
            }
        }
        if (item.mediaUrl == null || item.mediaUrl.isEmpty()) {
            try {
                String direct = Engine.directUrl(this, item.url, item.formatArgs());
                if (!direct.isEmpty()) {
                    db.setMediaUrl(item.id, direct);
                    QueueBus.notifyChanged();
                    Diag.log(this, "queue: media url resolved for #" + item.id);
                }
            } catch (Throwable tr) {
                Diag.log(this, "queue: media url failed: " + tr.getClass().getSimpleName());
            }
        }
        final String processId = "q" + item.id + "-" + System.currentTimeMillis();
        run.process = processId;
        try {
            if (!Engine.awaitReady(240)) {
                Diag.log(this, "queue: engine not ready: " + Engine.initError());
                throw new IllegalStateException("engine not ready: " + Engine.initError());
            }
            List<String> extra = FormatSelector.extraArgs(item.kind, item.container, item.quality);
            Engine.download(this, item.url, item.formatArgs(), extra, tmp, processId,
                    new Engine.Progress() {
                        @Override
                        public void onProgress(int percent, long etaSeconds, String line) {
                            ProgressParser.Snapshot snapshot = ProgressParser.parse(line);
                            if (percent >= 0) run.percent = percent;
                            if (snapshot.percent >= 0) run.percent = snapshot.percent;
                            if (!snapshot.speed.isEmpty()) run.speed = snapshot.speed;
                            if (!snapshot.eta.isEmpty()) run.eta = snapshot.eta;
                            long now = System.currentTimeMillis();
                            if (percent < 100 && now - lastNotifyAt < 500) return;
                            lastNotifyAt = now;
                            db.setProgressDetail(item.id, run.percent, snapshot.total,
                                    snapshot.speed, snapshot.eta, snapshot.frag);
                            updateNotification();
                            QueueBus.notifyChanged();
                        }
                    });

            QueueItem after = db.get(item.id);
            if (after != null && !QueueItem.STATUS_ACTIVE.equals(after.status)) {
                return;
            }

            File output = pickOutput(tmp);
            if (output == null) throw new IllegalStateException("no output file produced");
            Uri uri = Media.save(this, output);
            db.setDone(item.id, output.getName(), uri.toString(), output.length());
            Diag.log(this, "queue: done #" + item.id + " -> " + output.getName());

            Store.Item history = new Store.Item();
            history.title = output.getName();
            history.uri = uri.toString();
            history.quality = item.label;
            history.status = "done";
            history.ts = System.currentTimeMillis();
            Store.add(this, history);
            deleteRecursive(tmp);
        } catch (Throwable tr) {
            QueueItem after = db.get(item.id);
            String status = after == null ? "" : after.status;
            boolean handled = tr instanceof YoutubeDL.CanceledException
                    || QueueItem.STATUS_PAUSED.equals(status)
                    || QueueItem.STATUS_CANCELED.equals(status);
            boolean retryRaw = false;
            if (!handled) {
                Log.e(TAG, "download failed", tr);
                String message = tail(tr.getMessage());
                // An mp3 that could not be converted is not written as an mp3: the item is
                // retried once with no extraction at all, so the source file still lands.
                if (FormatSelector.KIND_AUDIO.equals(item.kind)
                        && !FormatSelector.AUDIO_RAW.equals(item.container)
                        && !FormatSelector.AUDIO_KEEP.equals(item.container)
                        && looksLikeConversionFailure(message)) {
                    deleteRecursive(tmp);
                    db.setFormat(item.id, FormatSelector.AUDIO_RAW,
                            FormatSelector.label(item.kind, FormatSelector.AUDIO_RAW,
                                    item.quality, item.codec));
                    db.setErrorText(item.id, "التحويل فشل، بينزل الملف زي ما هو");
                    db.setStatus(item.id, QueueItem.STATUS_QUEUED);
                    Diag.log(this, "queue: mp3 conversion failed for #" + item.id
                            + ", retrying with the source file as it is");
                    retryRaw = true;
                }
                Diag.log(this, "queue: error #" + item.id + " " + tr.getClass().getSimpleName()
                        + ": " + Diag.scrub(message));
                if (hasPartialFile(tmp)) {
                    // Keep what arrived: the next attempt continues from here.
                    db.setStatus(item.id, QueueItem.STATUS_INTERRUPTED);
                    db.setErrorText(item.id, ErrorTranslator.format(Diag.scrub(message)));
                    Diag.log(this, "queue: kept partial file for #" + item.id);
                } else if (!retryRaw) {
                    db.setError(item.id, ErrorTranslator.format(Diag.scrub(message)));
                }
            }
            if (retryRaw) {
                // The item is queued again; nudge the dispatcher once this run is out of the way.
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            Thread.sleep(400);
                        } catch (InterruptedException ignored) {
                            return;
                        }
                        runLoop();
                    }
                }).start();
            }
        } finally {
            run.process = null;
            QueueBus.notifyChanged();
        }
    }

    /** True when yt-dlp failed while turning the download into the target format, not before. */
    private static boolean looksLikeConversionFailure(String message) {
        if (message == null) return false;
        String lower = message.toLowerCase(java.util.Locale.US);
        return lower.contains("ffmpeg") || lower.contains("postprocess")
                || lower.contains("post-processing") || lower.contains("conversion failed")
                || lower.contains("audio-format");
    }

    private String tail(String message) {
        if (message == null) return "";
        String trimmed = message.trim();
        if (trimmed.length() > 400) trimmed = trimmed.substring(trimmed.length() - 400);
        return trimmed;
    }

    private boolean hasPartialFile(File dir) {
        File[] files = dir.listFiles();
        if (files == null) return false;
        for (File file : files) {
            if (file.isFile() && file.length() > 0) return true;
        }
        return false;
    }

    private File pickOutput(File dir) {
        File[] files = dir.listFiles();
        if (files == null) return null;
        File best = null;
        for (File f : files) {
            if (!f.isFile()) continue;
            String n = f.getName().toLowerCase();
            if (n.endsWith(".part") || n.endsWith(".ytdl") || n.endsWith(".temp")
                    || n.contains(".part-frag")) {
                continue;
            }
            if (best == null || f.length() > best.length()) best = f;
        }
        return best;
    }

    private void updateNotification() {
        if (runs.isEmpty()) {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(NOTIF_ID);
            return;
        }
        Run first = runs.values().iterator().next();
        int waiting = db.countByStatus(QueueItem.STATUS_QUEUED);
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null) nm.notify(NOTIF_ID, buildNotification(notificationTitle(first),
                first.percent, waiting, first.speed, first.eta, first.id));
    }

    private String notificationTitle(Run first) {
        if (runs.size() <= 1) return first.title;
        return getString(R.string.notif_running_many, runs.size());
    }

    private Notification buildNotification(String title, int percent, int waiting) {
        return buildNotification(title, percent, waiting, "", "", -1L);
    }

    private Notification buildNotification(String title, int percent, int waiting,
                                           String speed, String eta, long cancelId) {
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            b = new Notification.Builder(this, App.CHANNEL_DOWNLOADS);
        } else {
            b = new Notification.Builder(this);
        }
        b.setContentTitle(title)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(openAppIntent());

        StringBuilder text = new StringBuilder();
        if (percent >= 0) text.append(percent).append("%");
        else text.append(getString(R.string.preparing));
        if (speed != null && !speed.isEmpty()) text.append(" · ").append(speed);
        if (eta != null && !eta.isEmpty()) text.append(" · باقي ").append(eta);
        if (waiting > 0) {
            if (text.length() > 0) text.append(" · ");
            text.append(waiting).append(" في الطابور");
        }
        b.setContentText(text.toString());
        if (percent >= 0) {
            b.setProgress(100, percent, false);
        } else {
            b.setProgress(0, 0, true);
        }

        if (cancelId >= 0) {
            Intent cancel = new Intent(this, QueueService.class)
                    .setAction(ACTION_CANCEL)
                    .putExtra(EXTRA_ID, cancelId);
            b.addAction(new Notification.Action.Builder(
                    android.R.drawable.ic_menu_close_clear_cancel,
                    getString(R.string.cancel),
                    PendingIntent.getService(this, 1, cancel, pendingFlags())).build());
        }
        return b.build();
    }

    private int pendingFlags() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            return PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        }
        return PendingIntent.FLAG_UPDATE_CURRENT;
    }

    private PendingIntent openAppIntent() {
        Intent intent = new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(this, 2, intent, pendingFlags());
    }

    private void stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(Service.STOP_FOREGROUND_REMOVE);
        } else {
            stopForeground(true);
        }
    }

    private void deleteRecursive(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) deleteRecursive(child);
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }

    @Override
    public void onDestroy() {
        for (Run run : runs.values()) {
            if (run.process != null) Engine.cancel(run.process);
        }
        super.onDestroy();
    }
}
