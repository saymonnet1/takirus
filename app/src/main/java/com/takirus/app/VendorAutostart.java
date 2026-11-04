package com.takirus.app;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.List;

/**
 * Opens the vendor's own auto-start screen.
 *
 * Android has no API for the "auto start" switches that ColorOS, MIUI, EMUI and
 * friends add on top, so the only honest option is to bring the user to the right
 * screen. The list below is tried in order; the first component that actually
 * resolves wins, otherwise the app details page is opened as a last resort.
 */
public final class VendorAutostart {

    private VendorAutostart() { }

    private static final String[][] COLOROS = {
            {"com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"},
            {"com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"},
            {"com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity"},
            {"com.coloros.oppoguardelf", "com.coloros.powermanager.fuelgaue.PowerUsageModelActivity"},
            {"com.coloros.phonemanager", "com.coloros.phonemanager.appdetail.AppDetailActivity"},
    };

    private static final String[][] OTHERS = {
            {"com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"},
            {"com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"},
            {"com.huawei.systemmanager", "com.huawei.systemmanager.optimize.process.ProtectActivity"},
            {"com.samsung.android.lool", "com.samsung.android.sm.ui.battery.BatteryActivity"},
            {"com.oneplus.security", "com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity"},
            {"com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"},
            {"com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"},
    };

    /** @return true when some vendor screen was opened. */
    public static boolean open(Context context) {
        // Component names first; starting is the only reliable check, because
        // these activities often have no DEFAULT category to resolve against.
        for (String[] entry : entries()) {
            try {
                Intent intent = new Intent();
                intent.setComponent(new ComponentName(entry[0], entry[1]));
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(intent);
                return true;
            } catch (Exception ignored) {
                // try the next one
            }
        }

        // Some builds only answer to the literal action string.
        for (String action : actions()) {
            try {
                Intent intent = new Intent(action);
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(intent);
                return true;
            } catch (Exception ignored) {
                // try the next one
            }
        }

        return openAppDetails(context);
    }

    private static String[] actions() {
        return new String[] {
                "com.coloros.safecenter.permission.startup.StartupAppListActivity",
                "com.oppo.safe.permission.startup.StartupAppListActivity",
                "com.coloros.phonemanager.action.STARTUP_APP_LIST",
        };
    }

    /** Standard fallback: the system's own page for this app. */
    public static boolean openAppDetails(Context context) {
        try {
            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            intent.setData(Uri.parse("package:" + context.getPackageName()));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** The system dialog that exempts the app from battery optimisation. */
    public static boolean requestIgnoreBatteryOptimizations(Context context) {
        try {
            Intent intent = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
            intent.setData(Uri.parse("package:" + context.getPackageName()));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** The system list of apps exempt from battery optimisation. */
    public static boolean openBatterySettings(Context context) {
        try {
            Intent intent = new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            return true;
        } catch (Exception e) {
            return requestIgnoreBatteryOptimizations(context);
        }
    }

    public static boolean isIgnoringBatteryOptimizations(Context context) {
        try {
            android.os.PowerManager pm =
                    (android.os.PowerManager) context.getSystemService(Context.POWER_SERVICE);
            return pm != null && pm.isIgnoringBatteryOptimizations(context.getPackageName());
        } catch (Exception e) {
            return false;
        }
    }

    private static List<String[]> entries() {
        List<String[]> list = new ArrayList<>();
        String manufacturer = Build.MANUFACTURER == null ? "" : Build.MANUFACTURER.toLowerCase();
        if (manufacturer.contains("oppo") || manufacturer.contains("realme")
                || manufacturer.contains("oneplus")) {
            for (String[] e : COLOROS) list.add(e);
        }
        for (String[] e : OTHERS) list.add(e);
        return list;
    }
}
