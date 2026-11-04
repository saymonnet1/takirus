package com.takirus.app;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.content.ContextCompat;

import com.takirus.common.FileLog;
import com.takirus.framework.common.Log;
import com.takirus.framework.interfaces.ILogger;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Second chance for the autostart.
 *
 * Some vendor skins (ColorOS/Realme, MIUI) do not deliver BOOT_COMPLETED to an
 * app until the user whitelists it, but they do honour a persisted JobScheduler
 * job that the system reschedules after boot. The job starts the same service
 * and re-arms itself, so the detector comes back even when the broadcast is
 * swallowed.
 */
public class AutostartJobService extends JobService {

    private static final int JOB_ID = 1100;
    private static final ILogger logger = Log.Instance();

    /**
     * Arms a one-shot job that survives a reboot. The delay is short right after
     * a start and long while the service is already running, so the job is a
     * cheap safety net instead of a busy loop.
     */
    public static void schedule(Context context) {
        scheduleAfter(context, 15_000L);
    }

    public static void scheduleAfter(Context context, long delayMs) {
        try {
            JobScheduler scheduler = (JobScheduler) context.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (scheduler == null) return;

            JobInfo job = new JobInfo.Builder(JOB_ID,
                    new ComponentName(context, AutostartJobService.class))
                    .setPersisted(true)
                    .setMinimumLatency(delayMs)
                    .setOverrideDeadline(delayMs + 15_000L)
                    .build();
            int result = scheduler.schedule(job);
            diag("autostart job armed in " + (delayMs / 1000) + "s, result=" + result);
        } catch (Exception e) {
            logger.error(e);
            diag("autostart job scheduling failed: " + e);
        }
    }
    public static void cancel(Context context) {
        try {
            JobScheduler scheduler = (JobScheduler) context.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (scheduler != null) scheduler.cancel(JOB_ID);
        } catch (Exception ignored) { }
    }

    @Override
    public boolean onStartJob(JobParameters params) {
        if (!PreferencesHelper.getAutoStart()) {
            diag("autostart job fired, autostart is off: cancelled");
            diag("autostart job: disabled in settings, cancelled");
            cancel(this);
            return false;
        }

        if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.CAMERA)
                != PackageManager.PERMISSION_GRANTED) {
            diag("autostart job skipped: camera permission is not granted");
            return false;
        }

        if (isServiceRunning()) {
            // Nothing to do, but stay armed so the next boot starts quickly.
            scheduleAfter(this, 15_000L);
            return false;
        }

        diag("autostart job fired: service is not running");

        try {
            Intent service = new Intent(this, MainService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ContextCompat.startForegroundService(this, service);
            } else {
                startService(service);
            }
            diag("autostart job: MainService requested");
        } catch (Exception e) {
            diag("autostart job failed: " + e);
            logger.error(e);
        }

        scheduleAfter(this, 15_000L);
        return false;
    }

    private boolean isServiceRunning() {
        try {
            android.app.ActivityManager am =
                    (android.app.ActivityManager) getSystemService(ACTIVITY_SERVICE);
            if (am == null) return false;
            for (android.app.ActivityManager.RunningServiceInfo info
                    : am.getRunningServices(Integer.MAX_VALUE)) {
                if (MainService.class.getName().equals(info.service.getClassName())) return true;
            }
        } catch (Exception ignored) { }
        return false;
    }

    @Override
    public boolean onStopJob(JobParameters params) { return false; }

    private static void diag(String line) {
        FileLog.append("motion.log", new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
                .format(new Date()) + " " + line + "\n");
    }
}
