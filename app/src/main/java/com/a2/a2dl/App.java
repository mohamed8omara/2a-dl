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
            Engine.start(this);
        } catch (Throwable tr) {
            CrashLog.write(this, "engine start", tr);
        }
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
