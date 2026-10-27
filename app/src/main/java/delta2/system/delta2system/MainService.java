package delta2.system.delta2system;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import android.provider.Settings;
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

        requestIgnoreBatteryOptimization();

        createNotificationChannel();
        startForeground(NOTIF_ID, buildNotification());

        Log.i(TAG, "MainService started, wakeLock held=" + (wakeLock != null && wakeLock.isHeld())
                + ", publicPhotos=" + FileStructure.getPublicPhotosDisplayPath());

        moduleManager = new ModuleManager(this);
        showMainWindow();
        moduleManager.init();

        startHeartbeat();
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
                                + ", active=" + PreferencesHelper.getIsActiveModule("b2deddf0-3917-40d6-9117-9a98c7be0bcc")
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

    private void showMainWindow() {
        MainActivity.init(moduleManager);
        Intent i = new Intent(this, MainActivity.class);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(i);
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
                .setContentText("Motion detector running")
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

    private void requestIgnoreBatteryOptimization() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
                if (pm != null && !pm.isIgnoringBatteryOptimizations(getPackageName())) {
                    Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                            Uri.parse("package:" + getPackageName()));
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(i);
                }
            }
        } catch (Exception ignored) { }
    }

    private static long startTime;
    public static String getWorkingTime() {
        long uptime = Calendar.getInstance().getTimeInMillis() - startTime;
        return Helper.getWorkingTime(instance, uptime);
    }
}
