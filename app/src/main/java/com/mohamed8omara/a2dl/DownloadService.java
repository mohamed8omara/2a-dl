package com.mohamed8omara.a2dl;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;

import com.yausername.youtubedl_android.YoutubeDL;

import java.io.File;
import java.util.UUID;

public class DownloadService extends Service {

    public static final String ACTION_START = "com.mohamed8omara.a2dl.action.START";
    public static final String ACTION_CANCEL = "com.mohamed8omara.a2dl.action.CANCEL";
    public static final String EXTRA_URL = "url";
    public static final String EXTRA_QUALITY = "quality";
    public static final String EXTRA_LABEL = "label";

    private static final String TAG = "A2DL/Service";
    private static final int NOTIF_PROGRESS = 1001;
    private static final int NOTIF_RESULT = 1002;

    private volatile String processId = null;
    private volatile boolean canceled = false;
    private Thread worker = null;
    private long lastNotificationAt = 0L;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (ACTION_CANCEL.equals(intent.getAction())) {
            cancelCurrent();
            return START_NOT_STICKY;
        }

        final String url = intent.getStringExtra(EXTRA_URL);
        final String quality = intent.getStringExtra(EXTRA_QUALITY);
        final String label = intent.getStringExtra(EXTRA_LABEL);
        if (url == null || url.isEmpty()) {
            stopSelf();
            return START_NOT_STICKY;
        }

        Notification start = buildProgress(getString(R.string.preparing), 0, -1);
        startForeground(NOTIF_PROGRESS, start);
        run(url, quality == null ? Engine.Q_BEST : quality, label == null ? "" : label);
        return START_NOT_STICKY;
    }

    private void run(final String url, final String quality, final String label) {
        final String id = UUID.randomUUID().toString();
        processId = id;
        canceled = false;

        worker = new Thread(new Runnable() {
            @Override
            public void run() {
                File tmp = new File(getCacheDir(), "dl-" + id);
                try {
                    deleteRecursive(tmp);
                    if (!tmp.mkdirs()) throw new IllegalStateException("cannot create temp folder");
                    if (!Engine.awaitReady(240)) {
                        throw new IllegalStateException("engine not ready: " + Engine.initError());
                    }

                    Engine.download(DownloadService.this, url, quality, tmp, id,
                            new Engine.Progress() {
                                @Override
                                public void onProgress(int percent, long etaSeconds, String line) {
                                    long now = System.currentTimeMillis();
                                    if (percent < 100 && now - lastNotificationAt < 700) return;
                                    lastNotificationAt = now;
                                    NotificationManager nm =
                                            (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                                    if (nm != null) {
                                        nm.notify(NOTIF_PROGRESS,
                                                buildProgress(displayName(label, quality), percent, etaSeconds));
                                    }
                                }
                            });

                    if (canceled) {
                        finishCanceled();
                        return;
                    }

                    File output = pickOutput(tmp);
                    if (output == null) throw new IllegalStateException("no output file");
                    Uri uri = Media.save(DownloadService.this, output);

                    Store.Item item = new Store.Item();
                    item.title = output.getName();
                    item.uri = uri.toString();
                    item.quality = quality;
                    item.status = "done";
                    item.ts = System.currentTimeMillis();
                    Store.add(DownloadService.this, item);

                    finishDone(output.getName(), uri);
                } catch (Throwable tr) {
                    if (canceled || tr instanceof YoutubeDL.CanceledException) {
                        finishCanceled();
                        return;
                    }
                    Log.e(TAG, "download failed", tr);
                    finishFailed(tr.getMessage());
                } finally {
                    deleteRecursive(tmp);
                    processId = null;
                }
            }
        }, "a2dl-download");
        worker.start();
    }

    private void cancelCurrent() {
        canceled = true;
        String id = processId;
        if (id != null) Engine.cancel(id);
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null) nm.cancel(NOTIF_PROGRESS);
        if (worker == null) {
            stopSelf();
        }
    }

    private String displayName(String label, String quality) {
        if (label != null && !label.isEmpty()) return label;
        return getString(R.string.notif_downloading);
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

    private Notification buildProgress(String title, int percent, long etaSeconds) {
        Notification.Builder b = newBuilder();
        b.setContentTitle(title)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(openAppIntent());

        if (percent < 0) {
            b.setProgress(0, 0, true);
            b.setContentText(getString(R.string.preparing));
        } else {
            b.setProgress(100, percent, false);
            StringBuilder text = new StringBuilder();
            text.append(percent).append("%");
            if (etaSeconds > 0) {
                text.append(" · ").append(formatEta(etaSeconds));
            }
            b.setContentText(text.toString());
        }

        Notification.Builder cancelBuilder = newBuilder();
        cancelBuilder.setContentTitle(getString(R.string.cancel));
        Intent cancel = new Intent(this, DownloadService.class).setAction(ACTION_CANCEL);
        b.addAction(new Notification.Action.Builder(
                android.R.drawable.ic_menu_close_clear_cancel,
                getString(R.string.cancel),
                PendingIntent.getService(this, 1, cancel, pendingFlags())).build());
        return b.build();
    }

    private String formatEta(long seconds) {
        if (seconds < 60) return seconds + " ث";
        long minutes = seconds / 60;
        long rest = seconds % 60;
        if (minutes < 60) return minutes + ":" + (rest < 10 ? "0" + rest : String.valueOf(rest));
        long hours = minutes / 60;
        minutes = minutes % 60;
        return hours + ":" + (minutes < 10 ? "0" + minutes : String.valueOf(minutes));
    }

    private void finishDone(String title, Uri uri) {
        Notification.Builder b = newBuilder();
        b.setContentTitle(getString(R.string.notif_done))
                .setContentText(title)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setAutoCancel(true)
                .setStyle(new Notification.BigTextStyle().bigText(title + "\n" + getString(R.string.saved_to_downloads)))
                .setContentIntent(openFileIntent(uri, title));
        post(NOTIF_RESULT, b.build());
        stopSelf();
    }

    private void finishFailed(String message) {
        Notification.Builder b = newBuilder();
        String detail = message == null ? "" : message;
        if (detail.length() > 300) detail = detail.substring(detail.length() - 300);
        b.setContentTitle(getString(R.string.notif_failed))
                .setContentText(detail)
                .setSmallIcon(android.R.drawable.stat_notify_error)
                .setAutoCancel(true)
                .setStyle(new Notification.BigTextStyle().bigText(detail))
                .setContentIntent(openAppIntent());
        post(NOTIF_RESULT, b.build());
        stopSelf();
    }

    private void finishCanceled() {
        Notification.Builder b = newBuilder();
        b.setContentTitle(getString(R.string.notif_canceled))
                .setSmallIcon(android.R.drawable.stat_notify_error)
                .setAutoCancel(true)
                .setContentIntent(openAppIntent());
        post(NOTIF_RESULT, b.build());
        stopSelf();
    }

    private void post(int id, Notification notification) {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null) nm.notify(id, notification);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(Service.STOP_FOREGROUND_DETACH);
        } else {
            stopForeground(false);
        }
        NotificationManager nm2 = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm2 != null) nm2.cancel(NOTIF_PROGRESS);
    }

    private Notification.Builder newBuilder() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            return new Notification.Builder(this, App.CHANNEL_DOWNLOADS);
        }
        return new Notification.Builder(this);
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

    private PendingIntent openFileIntent(Uri uri, String title) {
        Intent intent = new Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, Media.mimeOf(title))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getActivity(this, 3, intent, pendingFlags());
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
        String id = processId;
        if (id != null) Engine.cancel(id);
        super.onDestroy();
    }
}
