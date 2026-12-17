package com.a2.a2dl;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** The alarm for a scheduled download fired: start the queue and arm the next one. */
public class ScheduleReceiver extends BroadcastReceiver {

    public static final String ACTION_ALARM = "com.a2.a2dl.SCHEDULED_START";

    @Override
    public void onReceive(Context context, Intent intent) {
        try {
            Diag.log(context, "scheduled start fired");
            QueueService.start(context);
            Scheduler.ensure(context);
        } catch (Throwable tr) {
            Diag.log(context, "scheduled start failed: " + tr.getClass().getSimpleName());
        }
    }
}
