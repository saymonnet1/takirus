package com.takirus.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.graphics.Color;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import android.util.Log;

import androidx.annotation.Nullable;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import com.takirus.common.FileLog;
import com.takirus.common.FileStructure;
import com.takirus.common.Helper;
import com.takirus.framework.interfaces.ILogger;
import com.takirus.app.View.main.MainActivity;
import com.takirus.wmotiondetector.motiondetector.Mediator.MediatorMD;

public class MainService extends Service {

    private static final String TAG = "d2s";
    private static final ILogger logger = com.takirus.framework.common.Log.Instance();

    public static final int NOTIF_ID = 1100;
    /** Separate short notification: the app has just started. */
    private static final int START_NOTIF_ID = 1101;
    public static final String CHANNEL_ID = "d2s_foreground";

    /** Wake-up from {@link FastResponseReceiver}: no chat message, only a nudge. */
    public static final String ACTION_FAST_PING = "com.takirus.app.action.FAST_PING";

    /** Battery temperature, degrees Celsius, that triggers the warning. */
    private static final double OVERHEAT_C = 45.0;
    private static final long OVERHEAT_REMIND_MS = 30L * 60L * 1000L;
    private static final long HEARTBEAT_SEC = 30L;

    /**
     * The detector needs a wake lock while it runs, but an unbounded one outlives
     * a crashed process and drains the battery. Acquire with a timeout and renew
     * it from the heartbeat instead.
     */
    private static final long WAKE_LOCK_TIMEOUT_MS = 10L * 60L * 1000L;

    ModuleManager moduleManager;
    com.takirus.app.schedule.Scheduler scheduler;
    static MainService instance;

    PowerManager.WakeLock wakeLock;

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
        // Keep the post-boot fallback armed while the app is alive.
        if (PreferencesHelper.getAutoStart()) AutostartJobService.schedule(this);
        instance = this;
        startTime = Calendar.getInstance().getTimeInMillis();

        acquireWakeLock();

        createNotificationChannel();
        if (!startForegroundSafely()) return;
        notifyStarted();

        Log.i(TAG, "MainService started, wakeLock held=" + (wakeLock != null && wakeLock.isHeld())
                + ", publicPhotos=" + FileStructure.getPublicPhotosDisplayPath());

        startModules();

        startHeartbeat();
        notifyChatStarted();
    }

    /**
     * Creates every module and the scheduler. Also used by a soft restart: the
     * service stays in the foreground (so Android allows it), while the modules,
     * their transports and the timers are recreated from scratch.
     */
    private void startModules() {
        moduleManager = new ModuleManager(this);
        // The service owns the ModuleManager; the window only binds to it.
        // Starting an activity from here is blocked since Android 10, so the UI
        // is opened by the launcher (StarterApp) or by tapping the notification.
        MainActivity.init(moduleManager);
        moduleManager.init();

        // Scheduled commands: one timer for the whole app, answered into the chat.
        scheduler = new com.takirus.app.schedule.Scheduler(this);
        scheduler.start();
        com.takirus.common.commands.CommandBus.register("at",
                new com.takirus.app.schedule.ScheduleCommands(scheduler));
        com.takirus.common.commands.CommandBus.register("restart", new RestartCommands(this));
        com.takirus.common.commands.CommandBus.register("startnotice", new ServiceCommands());
        com.takirus.common.commands.CommandBus.register("fast", new FastResponseCommands(this));
        com.takirus.common.commands.CommandBus.register("proxy", new ProxyCommands(this));
    }

    /**
     * Restart command: tears the modules down and builds them again. The process
     * and the foreground service keep running, so nothing depends on background
     * service or activity starts, which Android would block.
     */
    public void softRestart() {
        try {
            com.takirus.common.commands.CommandBus.unregister("at");
            com.takirus.common.commands.CommandBus.unregister("restart");
            if (scheduler != null) {
                scheduler.stop();
                scheduler = null;
            }
            if (moduleManager != null) {
                moduleManager.destroy();
                moduleManager = null;
            }
            Log.i(TAG, "soft restart: modules destroyed, rebuilding in a moment");
            // TDLib closes asynchronously and locks its database while it does, so
            // the new client is created after a short pause instead of immediately.
            new android.os.Handler(getMainLooper()).postDelayed(new Runnable() {
                @Override public void run() {
                    try {
                        startModules();
                        notifyChatStarted();
                        Log.i(TAG, "soft restart finished");
                    } catch (Exception e) {
                        logger.error(e);
                    }
                }
            }, 1500L);
        } catch (Exception e) {
            logger.error(e);
        }
    }

    public static MainService getInstance() {
        return instance;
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

        String action = intent == null ? null : intent.getAction();
        if (ACTION_FAST_PING.equals(action)) {
            // The alarm already woke the CPU; starting the service restores the
            // network path that Doze cut, so the next command arrives sooner.
            logLine("fast response wake-up");
            return START_STICKY;
        }

        String reason = intent == null ? "sticky restart" : "explicit start";
        if ((flags & START_FLAG_REDELIVERY) != 0) reason += ", redelivered";
        logLine("onStartCommand: " + reason + ", flags=" + flags + ", startId=" + startId);
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        Log.i(TAG, "MainService stopped");
        stopHeartbeat();
        MainActivity.destroy();
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        if (moduleManager != null) moduleManager.destroy();
        instance = null;
    }

    private void acquireWakeLock() {
        try {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            if (pm != null) {
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "d2s::MainService");
                wakeLock.setReferenceCounted(false);
                wakeLock.acquire(WAKE_LOCK_TIMEOUT_MS);
            }
        } catch (Exception e) {
            logger.error(e);
        }
    }

    private void logLine(String message) {
        try {
            FileLog.append("motion.log", HUMAN_TS.format(new Date()) + " service " + message + "\n");
        } catch (Exception ignored) { }
    }

    private void startHeartbeat() {
        try {
            heartbeat = Executors.newSingleThreadScheduledExecutor();
            heartbeat.scheduleAtFixedRate(new Runnable() {
                @Override
                public void run() {
                    try {
                        renewWakeLockIfNeeded();

                        String line = HUMAN_TS.format(new Date())
                                + " service alive, uptime=" + getWorkingTime()
                                + ", wakeLockHeld=" + (wakeLock != null && wakeLock.isHeld())
                                + ", active=" + MediatorMD.IsActive()
                                + ", publicPhotos=" + FileStructure.getPublicPhotosDisplayPath()
                                + "\n";
                        FileLog.append("motion.log", line);
                        checkOverheat();
                    } catch (Exception ignored) { }
                }
            }, HEARTBEAT_SEC, HEARTBEAT_SEC, TimeUnit.SECONDS);
        } catch (Exception e) {
            logger.error(e);
        }
    }

    /** Warns once per half an hour when the battery gets too hot. */
    private void checkOverheat() {
        try {
            Intent battery = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (battery == null) return;

            int raw = battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1);
            if (raw <= 0) return;

            double celsius = raw / 10.0;
            if (celsius < OVERHEAT_C) return;

            long now = System.currentTimeMillis();
            long last = PreferencesHelper.getOverheatWarnAt();
            if (now - last < OVERHEAT_REMIND_MS) return;

            com.takirus.ttelegram.transporttelegram.transport.TelegramTransport transport =
                    com.takirus.ttelegram.transporttelegram.LoginActivity.GetTransport();
            if (transport == null) return;

            PreferencesHelper.setOverheatWarnAt(now);
            transport.sendPlainText("⚠️ Телефон перегревается: " + String.format(Locale.US, "%.1f", celsius) + " °C\n"
                    + "Детекция может подтормаживать, а телефон — выключаться.\n"
                    + "Включите экономичный режим: /economy on");
            logLine("overheat warning sent at " + celsius + " C");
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

    /** The wake lock is acquired with a timeout, so the heartbeat keeps it alive. */
    private void renewWakeLockIfNeeded() {
        if (wakeLock == null || wakeLock.isHeld()) return;
        try {
            wakeLock.acquire(WAKE_LOCK_TIMEOUT_MS);
            logger.info("wake lock renewed");
        } catch (Exception e) {
            logger.error(e);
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

    /**
     * Tells the chat that the app is running. The transport is created by its
     * module and authorises later, so the call is retried until it exists; the
     * transport itself queues the message until the account is ready.
     */
    /** Do not spam the chat when the system restarts the service again and again. */
    private static final long START_NOTICE_MIN_INTERVAL_MS = 15L * 60L * 1000L;

    private void notifyChatStarted() {
        if (!PreferencesHelper.isStartNoticeEnabled() && !PreferencesHelper.isStartNoticeForced()) {
            logLine("start notice disabled in settings");
            return;
        }

        boolean forced = PreferencesHelper.isStartNoticeForced();
        long last = PreferencesHelper.getStartNoticeAt();
        long now = System.currentTimeMillis();
        if (!forced && last > 0 && now - last < START_NOTICE_MIN_INTERVAL_MS) {
            logLine("start notice suppressed: " + ((now - last) / 1000L)
                    + "s since the previous one");
            return;
        }
        PreferencesHelper.setStartNoticeForced(false);

        final android.os.Handler handler = new android.os.Handler(getMainLooper());
        handler.postDelayed(new Runnable() {
            private int attempts;

            @Override public void run() {
                com.takirus.ttelegram.transporttelegram.transport.TelegramTransport transport =
                        com.takirus.ttelegram.transporttelegram.LoginActivity.GetTransport();
                if (transport != null) {
                    transport.sendAppStarted();
                    PreferencesHelper.setStartNoticeAt(System.currentTimeMillis());
                    logLine("start notice sent, forced=" + forced);
                    return;
                }
                if (++attempts < 30) handler.postDelayed(this, 2000L);
            }
        }, 1500L);
    }

    /** One short notification on every launch (also after boot and after restart). */
    private void notifyStarted() {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm == null) return;

            Intent contentIntent = new Intent(this, MainActivity.class);
            int piFlags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
                piFlags |= PendingIntent.FLAG_IMMUTABLE;
            PendingIntent pi = PendingIntent.getActivity(this, 1, contentIntent, piFlags);

            Notification.Builder builder;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                builder = new Notification.Builder(this, CHANNEL_ID);
            } else {
                builder = new Notification.Builder(this);
            }
            builder.setSmallIcon(R.drawable.ic_notify_proc)
                    .setContentTitle(getString(R.string.app_name))
                    .setContentText(getString(R.string.app_started))
                    .setWhen(System.currentTimeMillis())
                    .setAutoCancel(true)
                    .setContentIntent(pi);
            nm.notify(START_NOTIF_ID, builder.build());
        } catch (Exception e) {
            logger.error(e);
        }
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null && nm.getNotificationChannel(CHANNEL_ID) == null) {
                NotificationChannel chan = new NotificationChannel(
                        CHANNEL_ID, getString(R.string.app_name), NotificationManager.IMPORTANCE_LOW);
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
