package com.takirus.app;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;

/**
 * Restarts the app completely: the process is killed and the system brings the
 * foreground service back.
 *
 * The service is declared START_STICKY, so Android restarts a service whose
 * process died — the app comes back as a fresh process and onCreate runs again
 * (foreground notification, modules, chat message). Nothing here needs background
 * activity or service starts, so no platform restriction applies.
 *
 * A fallback alarm is armed before the kill: if the sticky restart does not happen
 * for some reason, the system receives a request to start the service again.
 */
public final class AppRestart {

    /** The "restarting" answer needs a moment to leave TDLib. */
    private static final long MESSAGE_FLUSH_MS = 2000L;
    /** Small pause between closing the window and killing the process. */
    private static final long KILL_DELAY_MS = 500L;
    /** Safety net, long enough for the sticky restart to happen first. */
    private static final long FALLBACK_DELAY_MS = 15000L;

    private AppRestart() { }

    public static void restart(final Context context) {
        final Context app = context.getApplicationContext();
        // The user asked for this restart, so the new process must announce itself
        // even if it started only minutes ago.
        PreferencesHelper.setStartNoticeForced(true);
        final Handler handler = new Handler(Looper.getMainLooper());

        handler.postDelayed(new Runnable() {
            @Override public void run() {
                scheduleFallback(app);

                // Close the visible window first, so the user sees the app go away.
                com.takirus.app.View.main.MainActivity.finishAll();

                handler.postDelayed(new Runnable() {
                    @Override public void run() {
                        android.util.Log.i("takirus-restart", "killing the process for a clean restart");
                        Process.killProcess(Process.myPid());
                    }
                }, KILL_DELAY_MS);
            }
        }, MESSAGE_FLUSH_MS);
    }

    /**
     * Best-effort safety net: ask the system to start the service again a little
     * later. If the sticky restart already worked, this is a no-op for a running
     * service.
     */
    private static void scheduleFallback(Context app) {
        try {
            Intent intent = new Intent(app, MainService.class);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;

            PendingIntent pending;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                pending = PendingIntent.getForegroundService(app, 7, intent, flags);
            } else {
                pending = PendingIntent.getService(app, 7, intent, flags);
            }

            AlarmManager alarm = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
            if (alarm != null) {
                alarm.set(AlarmManager.RTC, System.currentTimeMillis() + FALLBACK_DELAY_MS, pending);
            }
        } catch (Exception e) {
            android.util.Log.w("takirus-restart", "cannot arm the fallback: " + e.getMessage());
        }
    }
}
