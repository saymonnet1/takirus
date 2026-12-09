package com.takirus.app;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/**
 * Optional "fast response" mode: a wake-up alarm every few minutes pulls the
 * process out of Doze, so the next chat command is handled with less delay.
 *
 * It costs battery, so it is off by default and controlled by the /fast command.
 */
public final class FastResponse {

    /** Doze buckets allow a wake-up like this roughly every few minutes. */
    public static final long INTERVAL_MS = 5L * 60L * 1000L;

    private static final int REQUEST_CODE = 21;

    private FastResponse() { }

    /** Always on since 1.1.7: the wake-ups measured well on real phones. */
    public static void apply(Context context) {
        schedule(context);
    }

    public static void schedule(Context context) {
        try {
            AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
            if (alarms == null) return;

            PendingIntent pending = pendingIntent(context);
            if (pending == null) return;

            long at = System.currentTimeMillis() + INTERVAL_MS;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarms.canScheduleExactAlarms()) {
                // Exact alarms are not allowed: an inexact wake-up still leaves Doze.
                alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending);
            } else {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending);
            }
        } catch (Exception e) {
            android.util.Log.w("takirus-fast", "cannot schedule: " + e);
        }
    }

    public static void cancel(Context context) {
        try {
            AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
            if (alarms == null) return;
            PendingIntent pending = pendingIntent(context);
            if (pending != null) alarms.cancel(pending);
        } catch (Exception ignored) { }
    }

    private static PendingIntent pendingIntent(Context context) {
        try {
            Intent intent = new Intent(context, FastResponseReceiver.class);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
            return PendingIntent.getBroadcast(context.getApplicationContext(), REQUEST_CODE, intent, flags);
        } catch (Exception e) {
            return null;
        }
    }
}
