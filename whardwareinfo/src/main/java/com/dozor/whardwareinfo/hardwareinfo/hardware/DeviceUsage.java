package com.dozor.whardwareinfo.hardwareinfo.hardware;

import android.app.ActivityManager;
import android.content.Context;
import android.os.Environment;
import android.os.StatFs;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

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
        // The frequency counters come before /proc/loadavg: the load average is a
        // queue length that easily sits near the core count on a busy phone and
        // then reads as a constant 100%.
        if (usage == null) {
            usage = fromCpufreq();
            if (usage != null) source = "cpufreq";
        }

        if (usage == null) {
            // No load figure is available, but the current frequency still says
            // whether the phone is idle or busy, and it is readable on most ROMs.
            String frequency = frequencyLine(cores);
            if (frequency != null) {
                journalWarn("cpu: load restricted, frequency only");
                return frequency;
            }

            Double averageLoad = readLoadAverage();
            if (averageLoad != null) {
                journalWarn("cpu: only loadavg is readable: " + averageLoad);
                return prefix + ", средняя нагрузка "
                        + String.format(Locale.US, "%.2f", averageLoad) + " (1 мин)";
            }

            journalWarn("cpu: no source answered (stat, uptime, cpufreq, sysfs all restricted)");
            return prefix + ", загрузка недоступна (система ограничила /proc)";
        }

        logOnce("source", source + ", usage=" + usage + "%");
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
     * Last resort: /proc/loadavg. It is a queue length, not a percentage, so it is
     * reported as "load 8.00 (1 min)" instead of being divided by the core count -
     * that division produced a constant 100% on a busy phone.
     */
    private static Double readLoadAverage() {
        BufferedReader reader = null;
        try {
            reader = new BufferedReader(new FileReader("/proc/loadavg"));
            String line = reader.readLine();
            if (line == null) return null;
            String[] parts = line.trim().split("\\s+");
            if (parts.length < 1) return null;
            return Double.parseDouble(parts[0]);
        } catch (Exception e) {
            return null;
        } finally {
            if (reader != null) try { reader.close(); } catch (Exception ignored) { }
        }
    }
    /**
     * Android 14 ROMs may hide the /proc counters while leaving the CPU
     * frequency statistics readable.
     *
     * Two independent estimates are derived from the same samples, because the
     * counters do not behave the same on every kernel:
     *
     *  - idle share: time spent at the lowest frequency of that core;
     *  - mean frequency: the time-weighted average against the min..max range.
     *
     * When every core reports zero idle ticks (some kernels only publish the
     * currently active frequency), the idle estimate degenerates to 100% and the
     * frequency estimate is used instead.
     */
    private static Integer fromCpufreq() {
        Map<Integer, Map<Long, Long>> first = readTimeInState();
        if (first.isEmpty()) return null;

        try {
            // A longer window smooths the governor boost that a single command causes.
            Thread.sleep(1000L);
        } catch (InterruptedException ignored) { }

        Map<Integer, Map<Long, Long>> second = readTimeInState();
        if (second.isEmpty()) return null;

        double idleSum = 0;
        double freqSum = 0;
        int counted = 0;
        int idleTicksTotal = 0;

        for (Map.Entry<Integer, Map<Long, Long>> core : second.entrySet()) {
            Map<Long, Long> before = first.get(core.getKey());
            if (before == null || before.isEmpty()) continue;

            long minFreq = Long.MAX_VALUE;
            long maxFreq = 0;
            for (Long freq : before.keySet()) {
                if (freq < minFreq) minFreq = freq;
                if (freq > maxFreq) maxFreq = freq;
            }

            long total = 0;
            long idle = 0;
            double weighted = 0;
            for (Map.Entry<Long, Long> state : core.getValue().entrySet()) {
                Long previous = before.get(state.getKey());
                if (previous == null) continue;
                long delta = state.getValue() - previous;
                if (delta <= 0) continue;
                total += delta;
                weighted += (double) state.getKey() * delta;
                if (state.getKey() == minFreq) idle += delta;
            }

            if (total <= 0) continue;

            idleTicksTotal += idle;
            idleSum += clamp01(1.0 - (double) idle / total);

            if (maxFreq > minFreq) {
                double meanFreq = weighted / total;
                freqSum += clamp01((meanFreq - minFreq) / (maxFreq - minFreq));
            } else {
                freqSum += clamp01(1.0 - (double) idle / total);
            }
            counted++;
        }

        if (counted == 0) return null;

        int idleBased = (int) Math.round(idleSum / counted * 100.0);
        int freqBased = (int) Math.round(freqSum / counted * 100.0);

        if (idleTicksTotal == 0) {
            logOnce("cpufreq", "no idle ticks, freqBased=" + freqBased + "%, cores=" + counted);
            return freqBased;
        }

        // Blend of the two estimates. Measured against top on this phone the idle
        // share reads a few points high and the mean frequency clearly low, so the
        // weighted value stays close to the system figure.
        int blended = (int) Math.round(idleBased * 0.7 + freqBased * 0.3);
        if (blended < 0) blended = 0;
        if (blended > 100) blended = 100;

        logOnce("cpufreq", "idleTicks=" + idleTicksTotal + ", idleBased=" + idleBased
                + "%, freqBased=" + freqBased + "%, blended=" + blended + "%, cores=" + counted);
        return blended;    }

    /** Diagnostics are written when they change, not on every refresh. */
    private static final java.util.Set<String> LOGGED = new java.util.HashSet<>();

    private static void logOnce(String key, String line) {
        synchronized (LOGGED) {
            if (!LOGGED.add(key + "|" + line)) return;
        }
        journalWarn(line);
    }

    private static double clamp01(double value) {
        if (value < 0) return 0;
        if (value > 1) return 1;
        return value;
    }

    /** Per-frequency time counters, grouped by core index. */
    private static Map<Integer, Map<Long, Long>> readTimeInState() {
        Map<Integer, Map<Long, Long>> result = new HashMap<>();
        int cores = Runtime.getRuntime().availableProcessors();

        for (int i = 0; i < cores; i++) {
            File file = new File("/sys/devices/system/cpu/cpu" + i
                    + "/cpufreq/stats/time_in_state");
            if (!file.canRead()) continue;

            Map<Long, Long> states = new HashMap<>();
            BufferedReader reader = null;
            try {
                reader = new BufferedReader(new FileReader(file));
                String line;
                while ((line = reader.readLine()) != null) {
                    String[] parts = line.trim().split("\\s+");
                    if (parts.length < 2) continue;
                    states.put(Long.parseLong(parts[0]), Long.parseLong(parts[1]));
                }
            } catch (Exception ignored) {
                // One unreadable core must not lose the others.
            } finally {
                if (reader != null) try { reader.close(); } catch (Exception ignored) { }
            }
            if (!states.isEmpty()) result.put(i, states);
        }
        return result;
    }
    /** "ЦП: 8 ядер, сейчас 1.2 ГГц, максимум 2.0 ГГц" when only frequencies exist. */
    private static String frequencyLine(int cores) {
        long max = 0;
        long sum = 0;
        int count = 0;

        for (int i = 0; i < cores; i++) {
            String dir = "/sys/devices/system/cpu/cpu" + i + "/cpufreq/";
            long current = readNumber(dir + "scaling_cur_freq");
            long highest = readNumber(dir + "cpuinfo_max_freq");
            if (current > 0) {
                sum += current;
                count++;
            }
            if (highest > max) max = highest;
        }

        if (count == 0 || max <= 0) return null;

        long average = sum / count;
        return "ЦП: " + cores + " " + coreWord(cores)
                + ", сейчас " + ghz(average) + ", максимум " + ghz(max);
    }

    private static long readNumber(String path) {
        BufferedReader reader = null;
        try {
            reader = new BufferedReader(new FileReader(path));
            String line = reader.readLine();
            if (line == null) return 0;
            return Long.parseLong(line.trim());
        } catch (Exception e) {
            return 0;
        } finally {
            if (reader != null) try { reader.close(); } catch (Exception ignored) { }
        }
    }

    private static String ghz(long khz) {
        return String.format(Locale.US, "%.1f ГГц", khz / 1000000.0);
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

    /**
     * WARN level on purpose: the journal level is user-configurable and default
     * settings hide INFO, which made earlier diagnostics invisible.
     */
    private static void journalWarn(String line) {
        try {
            android.util.Log.w("dozor-cpu", line);
        } catch (Exception ignored) { }
        try {
            com.dozor.framework.common.Log.Instance().warn("whi " + line);
        } catch (Exception ignored) { }
    }

    /** The journal explains which source answered, so a missing number is debuggable. */
    private static void journal(String line) {
        try {
            com.dozor.framework.common.Log.Instance().info("whi " + line);
        } catch (Exception ignored) { }
    }
}
