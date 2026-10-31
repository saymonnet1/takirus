package com.dozor.whardwareinfo.hardwareinfo.hardware;

import android.app.ActivityManager;
import android.content.Context;
import android.os.Environment;
import android.os.StatFs;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.Locale;

/**
 * Live load of the phone: processor, memory and storage.
 *
 * Numbers are read at the moment of the request, not cached, so "/info" answers
 * what is happening now. Everything is best-effort: ROMs restrict different
 * /proc files, so the processor load is tried through three independent
 * sources and the reply says which one answered (in the journal) instead of
 * showing a fake zero.
 */
public final class DeviceUsage {

    private DeviceUsage() { }

    /** "8 ядер, загрузка 12%" or an honest "загрузка недоступна". */
    public static String cpu() {
        int cores = Runtime.getRuntime().availableProcessors();
        String prefix = "ЦП: " + cores + " " + coreWord(cores);

        Integer usage = null;
        String source = "none";

        usage = fromProcStat();
        if (usage != null) source = "stat";

        if (usage == null) {
            usage = fromUptime(cores);
            if (usage != null) source = "uptime";
        }
        if (usage == null) {
            usage = fromLoadAvg(cores);
            if (usage != null) source = "loadavg";
        }

        if (usage == null) {
            journal("cpu: no source answered (stat, uptime, loadavg all restricted)");
            return prefix + ", загрузка недоступна (система ограничила /proc)";
        }

        journal("cpu: source=" + source + ", usage=" + usage + "%");
        return prefix + ", загрузка " + usage + "%";
    }

    /**
     * The usual way: /proc/stat. Android 14 often hides it from third-party apps.
     * Two samples 200 ms apart give the current load, not the average since boot.
     */
    private static Integer fromProcStat() {
        try {
            CpuStat stat = new CpuStat();
            stat.getTotalCpuUsage();
            if (!stat.isAvailable()) return null;
            Thread.sleep(200L);
            int usage = stat.getTotalCpuUsage();
            if (!stat.isAvailable() || usage < 0) return null;
            return usage;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Fallback: /proc/uptime reports total seconds and idle seconds summed over
     * all cores, so the busy share can be derived without /proc/stat.
     */
    private static Integer fromUptime(int cores) {
        try {
            double[] first = readUptime();
            if (first == null) return null;
            Thread.sleep(200L);
            double[] second = readUptime();
            if (second == null) return null;

            double deltaUp = second[0] - first[0];
            double deltaIdle = second[1] - first[1];
            if (deltaUp <= 0 || deltaIdle < 0) return null;

            double busy = 1.0 - (deltaIdle / (deltaUp * Math.max(1, cores)));
            if (busy < 0) busy = 0;
            if (busy > 1) busy = 1;
            return (int) Math.round(busy * 100);
        } catch (Exception e) {
            return null;
        }
    }

    /** Returns {uptimeSeconds, idleSeconds} or null when the file is not readable. */
    private static double[] readUptime() {
        BufferedReader reader = null;
        try {
            reader = new BufferedReader(new FileReader("/proc/uptime"));
            String line = reader.readLine();
            if (line == null) return null;
            String[] parts = line.trim().split("\\s+");
            if (parts.length < 2) return null;
            return new double[]{Double.parseDouble(parts[0]), Double.parseDouble(parts[1])};
        } catch (Exception e) {
            return null;
        } finally {
            if (reader != null) try { reader.close(); } catch (Exception ignored) { }
        }
    }

    /**
     * Last resort: /proc/loadavg. It is a one-minute average, not an instant
     * figure, and it is divided by the core count to look like a percentage.
     */
    private static Integer fromLoadAvg(int cores) {
        BufferedReader reader = null;
        try {
            reader = new BufferedReader(new FileReader("/proc/loadavg"));
            String line = reader.readLine();
            if (line == null) return null;
            String[] parts = line.trim().split("\\s+");
            if (parts.length < 1) return null;
            double load = Double.parseDouble(parts[0]);
            int usage = (int) Math.round(load / Math.max(1, cores) * 100);
            if (usage < 0) usage = 0;
            if (usage > 100) usage = 100;
            return usage;
        } catch (Exception e) {
            return null;
        } finally {
            if (reader != null) try { reader.close(); } catch (Exception ignored) { }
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

    /** The journal explains which source answered, so a missing number is debuggable. */
    private static void journal(String line) {
        try {
            com.dozor.framework.common.Log.Instance().info("whi " + line);
        } catch (Exception ignored) { }
    }
}
