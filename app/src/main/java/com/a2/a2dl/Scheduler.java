package com.a2.a2dl;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/**
 * Wakes the queue up when the next scheduled download is due. The alarm is re-armed after every
 * change, so a scheduled item survives the app being closed.
 */
public final class Scheduler {

    private static final int REQUEST_CODE = 4310;

    private Scheduler() {
    }

    public static void ensure(Context context) {
        try {
            QueueDb db = new QueueDb(context);
            long next = db.nextScheduledAt(System.currentTimeMillis());
            AlarmManager manager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
            if (manager == null) return;
            PendingIntent pending = pending(context);
            if (next <= 0) {
                manager.cancel(pending);
                Diag.log(context, "alarm cleared");
                return;
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !manager.canScheduleExactAlarms()) {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pending);
            } else {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pending);
            }
            Diag.log(context, "alarm set for " + next);
        } catch (Throwable tr) {
            Diag.log(context, "alarm failed: " + tr.getClass().getSimpleName());
        }
    }

    private static PendingIntent pending(Context context) {
        Intent intent = new Intent(context, ScheduleReceiver.class)
                .setAction(ScheduleReceiver.ACTION_ALARM);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getBroadcast(context, REQUEST_CODE, intent, flags);
    }
}
