package com.a2.a2dl;

import android.app.Application;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.os.Build;

public class App extends Application {

    public static final String CHANNEL_DOWNLOADS = "downloads";

    @Override
    public void onCreate() {
        installCrashHandler();
        try {
            Theme.apply(this);
        } catch (Throwable tr) {
            Diag.log(this, "theme apply failed: " + tr.getClass().getSimpleName());
        }
        super.onCreate();
        Diag.log(this, "App.onCreate");
        // Dynamic system colours are deliberately not applied: the Material3 dynamic-colour
        // callbacks run inside the framework's activity creation, where a theme mismatch
        // cannot be caught and takes the whole app down.
        try {
            createChannel();
        } catch (Throwable tr) {
            Diag.log(this, "notification channel failed: " + tr.getClass().getSimpleName());
        }
        try {
            watchNetwork();
        } catch (Throwable tr) {
            Diag.log(this, "network watch failed: " + tr.getClass().getSimpleName());
        }
        try {
            // The blocklists refresh themselves once a week, on Wi-Fi, without asking.
            ListUpdater.maybeRefresh(this);
        } catch (Throwable tr) {
            Diag.log(this, "list refresh failed: " + tr.getClass().getSimpleName());
        }
        try {
            Engine.start(this);
        } catch (Throwable tr) {
            CrashLog.write(this, "engine start", tr);
        }
    }

    /** «واي فاي بس»: as soon as a network is back, anything held for Wi-Fi rejoins the queue. */
    private void watchNetwork() {
        final android.net.ConnectivityManager cm =
                (android.net.ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        if (cm == null) return;
        cm.registerDefaultNetworkCallback(new android.net.ConnectivityManager.NetworkCallback() {
            @Override
            public void onAvailable(android.net.Network network) {
                try {
                    try {
                        ListUpdater.maybeRefresh(App.this);
                    } catch (Throwable tr) {
                        Diag.log(App.this, "list refresh on wifi failed: "
                                + tr.getClass().getSimpleName());
                    }
                    if (!NetRules.wifiOnly(App.this) || !NetRules.onWifi(App.this)) return;
                    QueueDb db = new QueueDb(App.this);
                    int back = db.requeueWaitingNetwork();
                    if (back > 0) {
                        Diag.log(App.this, "network: " + back + " items back from Wi-Fi wait");
                        QueueBus.notifyChanged();
                        QueueService.start(App.this);
                    }
                } catch (Throwable tr) {
                    Diag.log(App.this, "network resume failed: " + tr.getClass().getSimpleName());
                }
            }
        });
    }

    private void installCrashHandler() {
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread thread, Throwable error) {
                try {
                    CrashLog.write(App.this, "uncaught (" + thread.getName() + ")", error);
                    App.this.getSharedPreferences("a2dl", MODE_PRIVATE).edit()
                            .putString("last_crash", error.getClass().getSimpleName()
                                    + ": " + error.getMessage())
                            .putLong("last_crash_at", System.currentTimeMillis())
                            .apply();
                } catch (Throwable ignored) {
                }
                if (previous != null) previous.uncaughtException(thread, error);
            }
        });
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm == null) return;
        NotificationChannel ch = new NotificationChannel(
                CHANNEL_DOWNLOADS,
                getString(R.string.channel_downloads),
                NotificationManager.IMPORTANCE_LOW);
        ch.setShowBadge(false);
        nm.createNotificationChannel(ch);
    }
}
