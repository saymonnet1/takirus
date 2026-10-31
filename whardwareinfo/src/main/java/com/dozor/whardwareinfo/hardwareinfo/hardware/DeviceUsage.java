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
 * The processor figure is the difficult one: Android 14 closes /proc/stat,
 * /proc/uptime and /proc/loadavg to third-party apps, and the remaining
 * /sys/.../cpufreq counters only mean something when sampled over a stable
 * window. A background sampler therefore keeps the latest estimate current, and
 * both the dashboard card and "/info" read that single value - previously every
 * caller measured on its own, and a call from the TDLib thread could catch a
 * window of a few milliseconds and report 96% or 100%.
 */
public final class DeviceUsage {

    /** How often the sampler refreshes the estimate. */
    private static final long SAMPLE_PERIOD_MS = 1000L;
    /** Sampling window inside one refresh: long enough to see frequency changes. */
    private static final long WINDOW_MS = 600L;
    /** An estimate older than this is recomputed on demand. */
    private static final long STALE_MS = 8000L;
    /** How many one-second samples are averaged: the number moves over ~10 s. */
    private static final int WINDOW_SAMPLES = 10;

    private static final int[] samples = new int[WINDOW_SAMPLES];
    private static int sampleCount;
    private static int sampleIndex;
    private static volatile int lastUsage = -1;
    private static volatile long lastUsageAt;
    private static Thread sampler;

    private DeviceUsage() { }

    /** Starts the background sampler once; safe to call often. */
    public static synchronized void startSampler(Context context) {
        if (sampler != null && sampler.isAlive()) return;
        sampler = new Thread(new Runnable() {
            @Override public void run() {
                while (true) {
                    try {
                        Sample sample = measure();
                        if (sample != null) {
                            push(sample.usage);
                        }
                    } catch (Exception ignored) {
                    }
                    try {
                        Thread.sleep(SAMPLE_PERIOD_MS);
                    } catch (InterruptedException ignored) {
                        return;
                    }
                }
            }
        }, "device-load-sampler");
        sampler.setDaemon(true);
        sampler.start();
    }

    /** "8 ядер, загрузка 12%" — the average of the last ten one-second samples. */
    public static String cpu() {
        int cores = Runtime.getRuntime().availableProcessors();
        String prefix = "ЦП: " + cores + " " + coreWord(cores);

        int usage = average();
        if (usage < 0 || System.currentTimeMillis() - lastUsageAt > STALE_MS) {
            Sample sample = measure();
            if (sample != null) {
                push(sample.usage);
                usage = average();
            }
        }

        if (usage < 0) {
            String frequency = frequencyLine(cores);
            if (frequency != null) {
                return frequency;
            }
            Double averageLoad = readLoadAverage();
            if (averageLoad != null) {
                return prefix + ", средняя нагрузка "
                        + String.format(Locale.US, "%.2f", averageLoad) + " (1 мин)";
            }
            return prefix + ", загрузка недоступна (система ограничила /proc)";
        }

        // The current frequency is added as a faster-moving detail: the load is
        // averaged over ten seconds, the clock is read at this instant.
        String clock = currentClock(cores);
        return prefix + ", загрузка " + usage + "%" + (clock == null ? "" : ", " + clock);
    }

    private static synchronized void push(int usage) {
        samples[sampleIndex] = usage;
        sampleIndex = (sampleIndex + 1) % WINDOW_SAMPLES;
        if (sampleCount < WINDOW_SAMPLES) sampleCount++;
        lastUsage = usage;
        lastUsageAt = System.currentTimeMillis();
    }

    /** Mean of the filled samples, or -1 when nothing has been measured yet. */
    private static synchronized int average() {
        if (sampleCount == 0) return -1;
        long sum = 0;
        for (int i = 0; i < sampleCount; i++) sum += samples[i];
        return (int) Math.round((double) sum / sampleCount);
    }

    /** "1.2 ГГц" — the average of the cores that report their frequency. */
    private static String currentClock(int cores) {
        long sum = 0;
        int count = 0;
        for (int i = 0; i < cores; i++) {
            long current = readNumber("/sys/devices/system/cpu/cpu" + i
                    + "/cpufreq/scaling_cur_freq");
            if (current > 0) {
                sum += current;
                count++;
            }
        }
        if (count == 0) return null;
        return ghz(sum / count);
    }

    //region measurement

    private static final class Sample {
        final int usage;
        final String source;
        Sample(int usage, String source) { this.usage = usage; this.source = source; }
    }

    /**
     * Tries the sources in order. The frequency estimate comes before
     * /proc/loadavg, because the load average is a queue length that sits near
     * the core count on a busy phone and reads as a constant 100%.
     */
    private static Sample measure() {
        Integer usage = fromProcStat();
        if (usage != null) return new Sample(usage, "stat");

        usage = fromUptime();
        if (usage != null) return new Sample(usage, "uptime");

        usage = fromCpufreq();
        if (usage != null) return new Sample(usage, "cpufreq");

        return null;
    }

    private static Integer fromProcStat() {
        try {
            CpuStat stat = new CpuStat();
            stat.getTotalCpuUsage();
            if (!stat.isAvailable()) return null;
            sleep(WINDOW_MS);
            int usage = stat.getTotalCpuUsage();
            if (!stat.isAvailable() || usage < 0) return null;
            return usage;
        } catch (Exception e) {
            return null;
        }
    }

    private static Integer fromUptime() {
        int cores = Runtime.getRuntime().availableProcessors();
        try {
            double[] first = readUptime();
            if (first == null) return null;
            sleep(WINDOW_MS);
            double[] second = readUptime();
            if (second == null) return null;

            double deltaUp = second[0] - first[0];
            double deltaIdle = second[1] - first[1];
            if (deltaUp <= 0 || deltaIdle < 0) return null;

            double busy = 1.0 - (deltaIdle / (deltaUp * Math.max(1, cores)));
            return (int) Math.round(clamp01(busy) * 100);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Derives the load from the frequency counters: time at the lowest frequency
     * is treated as idle, and the time-weighted mean frequency gives the second
     * estimate. The reported number is a blend, calibrated against "top" on the
     * test phone.
     */
    private static Integer fromCpufreq() {
        Map<Integer, Map<Long, Long>> first = readTimeInState();
        if (first.isEmpty()) return null;

        sleep(WINDOW_MS);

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
            // No core reached its minimum frequency: the phone is genuinely busy,
            // and the frequency estimate is the only one available.
            return freqBased;
        }

        int blended = (int) Math.round(idleBased * 0.7 + freqBased * 0.3);
        if (blended < 0) blended = 0;
        if (blended > 100) blended = 100;
        return blended;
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

    //endregion

    //region memory and storage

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

    //endregion

    //region helpers

    private static void sleep(long millis) {
        long until = System.currentTimeMillis() + millis;
        while (true) {
            long left = until - System.currentTimeMillis();
            if (left <= 0) return;
            try {
                Thread.sleep(left);
            } catch (InterruptedException e) {
                // Keep waiting: a short window is exactly what produced the wild
                // 96%/100% figures on the TDLib thread. The flag is cleared so the
                // next sleep actually sleeps instead of spinning.
                Thread.interrupted();
            }
        }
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

    private static double clamp01(double value) {
        if (value < 0) return 0;
        if (value > 1) return 1;
        return value;
    }

    private static String ghz(long khz) {
        return String.format(Locale.US, "%.1f ГГц", khz / 1000000.0);
    }

    //endregion
}
