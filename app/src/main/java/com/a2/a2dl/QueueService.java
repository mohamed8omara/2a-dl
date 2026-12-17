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
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Runs the download queue one item at a time and keeps the notification in sync.
 *
 * <p>The queue states and the "one active item, the rest wait" model follow YTDLnis
 * (deniscerri/ytdlnis, GPL-3.0), {@code util/DownloadQueueUtil.kt} at 1.9.1.1.
 * This implementation is written for 2A DL.
 */
public class QueueService extends Service {

    public static final String ACTION_RUN = "com.a2.a2dl.RUN";
    public static final String ACTION_CANCEL = "com.a2.a2dl.CANCEL";
    public static final String ACTION_PAUSE = "com.a2.a2dl.PAUSE";
    public static final String ACTION_RETRY = "com.a2.a2dl.RETRY";
    public static final String EXTRA_ID = "id";

    private static final String TAG = "A2DL/Queue";
    private static final int NOTIF_ID = 2001;

    private final AtomicBoolean working = new AtomicBoolean(false);
    private volatile long currentId = -1;
    private volatile String currentProcess = null;
    private volatile String currentTitle = "";
    private volatile int currentPercent = -1;
    private volatile String currentSpeed = "";
    private volatile String currentEta = "";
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

        if (working.get()) {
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
        if (id == currentId && currentProcess != null) {
            Engine.cancel(currentProcess);
        }
        if (QueueItem.STATUS_CANCELED.equals(status)) {
            deleteRecursive(new File(new File(getCacheDir(), "dl"), String.valueOf(id)));
        }
        QueueBus.notifyChanged();
        updateNotification();
    }

    private void runLoop() {
        if (!working.compareAndSet(false, true)) return;
        Thread worker = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    while (true) {
                        QueueItem item = db.nextDue(System.currentTimeMillis());
                        if (item == null) break;
                        process(item);
                    }
                } finally {
                    working.set(false);
                    currentId = -1;
                    currentProcess = null;
                    QueueBus.notifyChanged();
                    // Anything scheduled for later keeps its own wake-up.
                    Scheduler.ensure(QueueService.this);
                    stopForegroundCompat();
                    stopSelf();
                }
            }
        }, "a2dl-queue");
        worker.start();
    }

    private void process(final QueueItem item) {
        currentId = item.id;
        currentTitle = item.title == null || item.title.isEmpty() ? item.url : item.title;
        currentPercent = -1;
        currentSpeed = "";
        currentEta = "";
        db.setStatus(item.id, QueueItem.STATUS_ACTIVE);
        updateNotification();
        QueueBus.notifyChanged();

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
                    currentTitle = real;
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
        currentProcess = processId;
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
                            if (percent >= 0) currentPercent = percent;
                            if (snapshot.percent >= 0) currentPercent = snapshot.percent;
                            if (!snapshot.speed.isEmpty()) currentSpeed = snapshot.speed;
                            if (!snapshot.eta.isEmpty()) currentEta = snapshot.eta;
                            long now = System.currentTimeMillis();
                            if (percent < 100 && now - lastNotifyAt < 500) return;
                            lastNotifyAt = now;
                            db.setProgressDetail(item.id, currentPercent, snapshot.total,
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
            if (!handled) {
                Log.e(TAG, "download failed", tr);
                String message = tail(tr.getMessage());
                Diag.log(this, "queue: error #" + item.id + " " + tr.getClass().getSimpleName()
                        + ": " + Diag.scrub(message));
                if (hasPartialFile(tmp)) {
                    // Keep what arrived: the next attempt continues from here.
                    db.setStatus(item.id, QueueItem.STATUS_INTERRUPTED);
                    db.setErrorText(item.id, ErrorTranslator.format(Diag.scrub(message)));
                    Diag.log(this, "queue: kept partial file for #" + item.id);
                } else {
                    db.setError(item.id, ErrorTranslator.format(Diag.scrub(message)));
                }
            }
        } finally {
            currentProcess = null;
            QueueBus.notifyChanged();
        }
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
        if (currentId < 0) {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(NOTIF_ID);
            return;
        }
        int waiting = db.countByStatus(QueueItem.STATUS_QUEUED);
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null) nm.notify(NOTIF_ID, buildNotification(currentTitle, currentPercent, waiting));
    }

    private Notification buildNotification(String title, int percent, int waiting) {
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
        if (currentSpeed != null && !currentSpeed.isEmpty()) text.append(" · ").append(currentSpeed);
        if (currentEta != null && !currentEta.isEmpty()) text.append(" · باقي ").append(currentEta);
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

        Intent cancel = new Intent(this, QueueService.class)
                .setAction(ACTION_CANCEL)
                .putExtra(EXTRA_ID, currentId);
        b.addAction(new Notification.Action.Builder(
                android.R.drawable.ic_menu_close_clear_cancel,
                getString(R.string.cancel),
                PendingIntent.getService(this, 1, cancel, pendingFlags())).build());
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
        String process = currentProcess;
        if (process != null) Engine.cancel(process);
        super.onDestroy();
    }
}
