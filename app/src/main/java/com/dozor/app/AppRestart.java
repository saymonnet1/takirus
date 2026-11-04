package com.dozor.app;

import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

/**
 * Restarts the app.
 *
 * The first attempt used the AlarmManager to relaunch the launcher activity after
 * killing the process, but Android blocks background activity starts, so nothing
 * came back. The service now rebuilds its modules in place: the process and the
 * foreground service stay alive, which needs no special permission, while TDLib,
 * the detector and the scheduler start from scratch.
 */
public final class AppRestart {

    /** The chat answer needs a moment to leave TDLib before the transport closes. */
    private static final long MESSAGE_FLUSH_MS = 1200L;

    private AppRestart() { }

    public static void restart(final Context context) {
        final Context app = context.getApplicationContext();
        final Handler handler = new Handler(Looper.getMainLooper());

        handler.postDelayed(new Runnable() {
            @Override public void run() {
                // A restart closes the window: the modules are rebuilt in the
                // foreground service, which keeps running in the background.
                com.dozor.app.View.main.MainActivity.finishAll();

                MainService service = MainService.getInstance();
                if (service != null) {
                    service.softRestart();
                    return;
                }
                // No service instance (it was stopped): start a fresh one.
                try {
                    Intent intent = new Intent(app, MainService.class);
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        app.startForegroundService(intent);
                    } else {
                        app.startService(intent);
                    }
                } catch (Exception e) {
                    android.util.Log.w("dozor-restart",
                            "cannot start the service: " + e.getMessage());
                }
            }
        }, MESSAGE_FLUSH_MS);
    }
}