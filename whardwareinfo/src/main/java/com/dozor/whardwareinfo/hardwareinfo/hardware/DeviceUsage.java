package com.dozor.whardwareinfo.hardwareinfo.hardware;

import android.app.ActivityManager;
import android.content.Context;
import android.os.Environment;
import android.os.StatFs;

import java.io.File;
import java.util.Locale;

/**
 * Live load of the phone: processor, memory and storage.
 *
 * Numbers are read at the moment of the request, not cached, so "/info" answers
 * what is happening now. Everything is best-effort: a ROM may deny /proc/stat or
 * a path may be unavailable, and the answer then says so instead of showing 0%.
 */
public final class DeviceUsage {

    private DeviceUsage() { }

    /** "8 ядер, загрузка 12%" or an honest "загрузка недоступна". */
    public static String cpu() {
        int cores = Runtime.getRuntime().availableProcessors();
        String prefix = "ЦП: " + cores + " " + coreWord(cores);

        CpuStat stat = new CpuStat();
        try {
            // Two samples a moment apart give the current load instead of the
            // average since boot.
            stat.getTotalCpuUsage();
            Thread.sleep(200L);
            int usage = stat.getTotalCpuUsage();

            if (!stat.isAvailable() || usage < 0) {
                return prefix + ", загрузка недоступна (система закрыла /proc/stat)";
            }
            return prefix + ", загрузка " + usage + "%";
        } catch (Exception e) {
            return prefix + ", загрузка недоступна";
        }
    }

    /** "ОЗУ: занято 3,2 из 7,4 ГБ (43%), свободно 4,2 ГБ". */
    public static String ram(Context context) {
        try {
            ActivityManager manager =
                    (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            if (manager == null) return "ОЗУ: недоступно";

            ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
            manager.getMemoryInfo(info);

            long total = info.totalMem;
            long free = info.availMem;
            long used = Math.max(0, total - free);
            int percent = total > 0 ? (int) (used * 100 / total) : 0;

            return "ОЗУ: занято " + gb(used) + " из " + gb(total)
                    + " (" + percent + "%), свободно " + gb(free);
        } catch (Exception e) {
            return "ОЗУ: недоступно";
        }
    }

    /** "Накопитель: занято 45 из 118 ГБ (38%), свободно 73 ГБ". */
    public static String storage() {
        try {
            File path = Environment.getDataDirectory();
            if (path == null) return "Накопитель: недоступно";

            StatFs stat = new StatFs(path.getAbsolutePath());
            long total = stat.getBlockCountLong() * stat.getBlockSizeLong();
            long free = stat.getAvailableBlocksLong() * stat.getBlockSizeLong();
            long used = Math.max(0, total - free);
            int percent = total > 0 ? (int) (used * 100 / total) : 0;

            return "Накопитель: занято " + gb(used) + " из " + gb(total)
                    + " (" + percent + "%), свободно " + gb(free);
        } catch (Exception e) {
            return "Накопитель: недоступно";
        }
    }

    /** Short block for /info: CPU, RAM and storage on three lines. */
    public static String all(Context context) {
        return cpu() + "\n" + ram(context) + "\n" + storage();
    }

    private static String gb(long bytes) {
        double gb = bytes / 1024.0 / 1024.0 / 1024.0;
        return String.format(Locale.US, "%.1f ГБ", gb);
    }

    private static String coreWord(int cores) {
        int mod10 = cores % 10;
        int mod100 = cores % 100;
        if (mod10 == 1 && mod100 != 11) return "ядро";
        if (mod10 >= 2 && mod10 <= 4 && (mod100 < 12 || mod100 > 14)) return "ядра";
        return "ядер";
    }
}
