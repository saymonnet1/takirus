package com.dozor.app;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;

/**
 * Restarts the app.
 *
 * The process cannot be restarted from inside, so the relaunch is handed to the
 * AlarmManager first: a pending intent opens the launcher activity in a couple of
 * seconds, which starts the foreground service again. The current process is then
 * stopped, so nothing keeps running next to the new instance.
 */
public final class AppRestart {

    private static final int REQUEST_CODE = 4711;
    // The chat answer is queued in TDLib and needs a moment to leave the device
    // before the process is killed, otherwise the user sees silence.
    private static final long RELAUNCH_DELAY_MS = 4000L;
    private static final long KILL_DELAY_MS = 2500L;

    private static final String TAG = "dozor-restart";

    private AppRestart() { }

    public static void restart(final Context context) {
        Context app = context.getApplicationContext();

        try {
            Intent intent = new Intent(app, com.dozor.app.View.StarterApp.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);

            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;

            PendingIntent pending = PendingIntent.getActivity(app, REQUEST_CODE, intent, flags);
            AlarmManager alarm = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
            if (alarm != null) {
                alarm.set(AlarmManager.RTC, System.currentTimeMillis() + RELAUNCH_DELAY_MS, pending);
            }
        } catch (Exception e) {
            android.util.Log.w(TAG, "cannot schedule relaunch: " + e.getMessage());
        }

        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override public void run() {
                try {
                    app.stopService(new Intent(app, MainService.class));
                } catch (Exception ignored) { }
                Process.killProcess(Process.myPid());
            }
        }, KILL_DELAY_MS);
    }
}
