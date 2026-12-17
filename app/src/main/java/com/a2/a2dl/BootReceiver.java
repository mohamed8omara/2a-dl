package com.a2.a2dl;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/**
 * After the phone restarts, downloads that were running can continue.
 *
 * <p>From Android 15 a data-transfer foreground service may not be started from a boot
 * broadcast, so this only posts a notification the user taps. (Same conclusion as Zajil's
 * ADR-0012, section 3.)
 */
public class BootReceiver extends BroadcastReceiver {

    private static final int NOTIF = 3001;

    @Override
    public void onReceive(Context context, Intent intent) {
        try {
            if (intent == null || !Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) return;
            QueueDb db = new QueueDb(context);
            int waiting = db.countByStatus(QueueItem.STATUS_INTERRUPTED)
                    + db.countByStatus(QueueItem.STATUS_QUEUED)
                    + db.countByStatus(QueueItem.STATUS_ACTIVE);
            db.markStaleInterrupted();
            // Alarms do not survive a reboot; a scheduled download needs its wake-up back.
            Scheduler.ensure(context);
            Diag.log(context, "boot: " + waiting + " waiting downloads");
            if (waiting <= 0) return;

            Notification.Builder builder;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                builder = new Notification.Builder(context, App.CHANNEL_DOWNLOADS);
            } else {
                builder = new Notification.Builder(context);
            }
            Intent open = new Intent(context, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            int flags = Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                    ? PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                    : PendingIntent.FLAG_UPDATE_CURRENT;
            builder.setContentTitle("فيه تنزيلات متوقفة")
                    .setContentText("اضغط لاستكمال " + waiting + " تنزيل")
                    .setSmallIcon(android.R.drawable.stat_sys_download)
                    .setAutoCancel(true)
                    .setContentIntent(PendingIntent.getActivity(context, 11, open, flags));

            NotificationManager nm =
                    (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(NOTIF, builder.build());
        } catch (Throwable tr) {
            Diag.log(context, "boot receiver failed: " + tr.getClass().getSimpleName());
        }
    }
}
