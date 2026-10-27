package delta2.system.delta2system;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import android.util.Log;

import androidx.annotation.Nullable;

import java.io.File;
import java.io.FileWriter;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import delta2.system.common.FileStructure;
import delta2.system.common.Helper;
import delta2.system.framework.interfaces.ILogger;
import delta2.system.delta2system.View.main.MainActivity;
import delta2.system.wmotiondetector.motiondetector.Mediator.MediatorMD;

public class MainService extends Service {

    private static final String TAG = "d2s";
    private static final ILogger logger = delta2.system.framework.common.Log.Instance();

    public static final int NOTIF_ID = 1100;
    public static final String CHANNEL_ID = "d2s_foreground";
    private static final long HEARTBEAT_SEC = 30L;

    ModuleManager moduleManager;
    static MainService instance;

    PowerManager.WakeLock wakeLock;
    WifiManager.WifiLock wifiLock;

    private ScheduledExecutorService heartbeat;

    private static final SimpleDateFormat HUMAN_TS =
            new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US);

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        instance = this;
        startTime = Calendar.getInstance().getTimeInMillis();

        acquireWakeLock();

        try {
            WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm != null) {
                wifiLock = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "d2s::MainService");
                wifiLock.acquire();
            }
        } catch (Exception ignored) { }

        createNotificationChannel();
        if (!startForegroundSafely()) return;

        Log.i(TAG, "MainService started, wakeLock held=" + (wakeLock != null && wakeLock.isHeld())
                + ", publicPhotos=" + FileStructure.getPublicPhotosDisplayPath());

        moduleManager = new ModuleManager(this);
        // The service owns the ModuleManager; the window only binds to it.
        // Starting an activity from here is blocked since Android 10, so the UI
        // is opened by the launcher (StarterApp) or by tapping the notification.
        MainActivity.init(moduleManager);
        moduleManager.init();

        startHeartbeat();
    }

    /**
     * On Android 14 a camera-type foreground service refuses to start unless
     * FOREGROUND_SERVICE_CAMERA is declared and CAMERA is granted, so this call
     * can throw. Degrade instead of crashing: report and stop.
     */
    private boolean startForegroundSafely() {
        try {
            startForeground(NOTIF_ID, buildNotification());
            return true;
        } catch (Exception e) {
            logger.error("cannot enter foreground, camera foreground service type not permitted");
            logger.error(e);
            stopSelf();
            return false;
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (wakeLock == null || !wakeLock.isHeld()) acquireWakeLock();
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        Log.i(TAG, "MainService stopped");
        stopHeartbeat();
        MainActivity.destroy();
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        if (wifiLock != null && wifiLock.isHeld()) wifiLock.release();
        if (moduleManager != null) moduleManager.destroy();
        instance = null;
    }

    private void acquireWakeLock() {
        try {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            if (pm != null) {
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "d2s::MainService");
                wakeLock.setReferenceCounted(false);
                wakeLock.acquire();
            }
        } catch (Exception e) {
            logger.error(e);
        }
    }

    private void startHeartbeat() {
        try {
            heartbeat = Executors.newSingleThreadScheduledExecutor();
            heartbeat.scheduleAtFixedRate(new Runnable() {
                @Override
                public void run() {
                    try {
                        File logDir = new File(FileStructure.GetLogPathDir());
                        if (!logDir.exists()) logDir.mkdirs();
                        File logFile = new File(logDir, "motion.log");

                        String line = HUMAN_TS.format(new Date())
                                + " service alive, uptime=" + getWorkingTime()
                                + ", wakeLockHeld=" + (wakeLock != null && wakeLock.isHeld())
                                + ", active=" + MediatorMD.IsActive()
                                + ", publicPhotos=" + FileStructure.getPublicPhotosDisplayPath()
                                + "\n";
                        try (FileWriter fw = new FileWriter(logFile, true)) {
                            fw.write(line);
                            fw.flush();
                        }
                    } catch (Exception ignored) { }
                }
            }, HEARTBEAT_SEC, HEARTBEAT_SEC, TimeUnit.SECONDS);
        } catch (Exception e) {
            logger.error(e);
        }
    }

    private void stopHeartbeat() {
        if (heartbeat != null) {
            heartbeat.shutdownNow();
            heartbeat = null;
        }
    }

    public static void stopApp() {
        if (instance != null) instance.stopSelf();
    }

    private Notification buildNotification() {
        Intent contentIntent = new Intent(this, MainActivity.class);
        int piFlags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
            piFlags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pi = PendingIntent.getActivity(this, 0, contentIntent, piFlags);

        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder = new Notification.Builder(this, CHANNEL_ID);
        } else {
            builder = new Notification.Builder(this);
        }
        return builder
                .setSmallIcon(R.drawable.ic_notify_proc)
                .setContentTitle(getString(R.string.app_name))
                .setContentText(getString(R.string.detector_running))
                .setOnlyAlertOnce(true)
                .setOngoing(true)
                .setContentIntent(pi)
                .build();
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null && nm.getNotificationChannel(CHANNEL_ID) == null) {
                NotificationChannel chan = new NotificationChannel(
                        CHANNEL_ID, "delta2system", NotificationManager.IMPORTANCE_LOW);
                chan.setLightColor(Color.BLUE);
                chan.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);
                nm.createNotificationChannel(chan);
            }
        }
    }

    private static long startTime;
    public static String getWorkingTime() {
        long uptime = Calendar.getInstance().getTimeInMillis() - startTime;
        return Helper.getWorkingTime(instance, uptime);
    }
}
