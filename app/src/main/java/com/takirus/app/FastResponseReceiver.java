package com.takirus.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.PowerManager;

import androidx.core.content.ContextCompat;

/**
 * Wakes the process once per {@link FastResponse#INTERVAL_MS}.
 *
 * The service start itself is what restores network access after Doze; no chat
 * message is sent, so this does not annoy the user.
 */
public class FastResponseReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        PowerManager power = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        PowerManager.WakeLock lock = null;
        try {
            if (power != null) {
                lock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "takirus::fast");
                lock.acquire(20_000L);
            }

            Intent service = new Intent(context, MainService.class).setAction(MainService.ACTION_FAST_PING);
            ContextCompat.startForegroundService(context, service);
        } catch (Exception e) {
            android.util.Log.w("takirus-fast", "wake-up failed: " + e);
        } finally {
            FastResponse.schedule(context);
            // The wake lock is acquired with a 20 s timeout and releases itself, so
            // the CPU stays awake while the service restores the network path.
        }
    }
}
