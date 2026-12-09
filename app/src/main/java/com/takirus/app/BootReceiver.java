package com.takirus.app;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.content.ContextCompat;

import com.takirus.framework.common.Log;
import com.takirus.framework.interfaces.ILogger;

/**
 * Starts the detector after boot.
 *
 * The service is started directly: launching an activity from a broadcast
 * receiver is blocked since Android 10. A camera-type foreground service may
 * still be started from BOOT_COMPLETED while targetSdk stays below 35 (Android
 * 15 forbids camera/dataSync FGS from boot receivers), so keep that in mind
 * before bumping targetSdk.
 */
public class BootReceiver extends BroadcastReceiver {

    private static final ILogger logger = Log.Instance();

    @Override
    public void onReceive(Context context, Intent intent) {
        diag("boot receiver: " + (intent == null ? "null" : intent.getAction())
                + ", autostart=" + PreferencesHelper.getAutoStart());

        // Re-arm the always-on Doze wake-ups even when autostart itself is off.
        FastResponse.apply(context);

        if (!PreferencesHelper.getAutoStart()) return;

        // Arm the job as well: some vendor skins swallow BOOT_COMPLETED but run
        // persisted jobs, so this is the second road to the service.
        AutostartJobService.schedule(context);

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)
                != PackageManager.PERMISSION_GRANTED) {
            logger.warn("autostart skipped: camera permission is not granted");
            return;
        }

        try {
            Intent service = new Intent(context, MainService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                ContextCompat.startForegroundService(context, service);
            else
                context.startService(service);
            logger.info("autostart: MainService requested after boot");
            diag("boot receiver: MainService requested");
        } catch (Exception e) {
            logger.error("autostart failed");
            logger.error(e);
            diag("boot receiver: failed " + e);
        }
    }

    private static void diag(String line) {
        com.takirus.common.FileLog.append("motion.log",
                new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", java.util.Locale.US)
                        .format(new java.util.Date()) + " " + line + "\n");
    }
}
