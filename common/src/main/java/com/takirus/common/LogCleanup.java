package com.takirus.common;

import android.content.Context;

import java.io.File;
import java.util.Arrays;
import java.util.Comparator;

/**
 * Keeps log files from filling the phone.
 *
 * Logback rotates in 3 MB files, TDLib keeps its own 5 MB stream and the chat's
 * "get log" leaves copies in the cache. This class trims all three on app start:
 * old copies go first, then old archives, while the newest files always stay.
 */
public final class LogCleanup {

    /** Copies made for sending are useful only while the upload runs. */
    private static final long CACHE_MAX_AGE_MS = 24L * 60L * 60L * 1000L;
    /** Keep this many rotated logback archives. */
    private static final int LOGBACK_KEEP = 3;
    /** Keep rotated TDLib files for this long. */
    private static final long TDLIB_MAX_AGE_MS = 7L * 24L * 60L * 60L * 1000L;

    private LogCleanup() { }

    public static void run(Context context) {
        if (context == null) return;
        long now = System.currentTimeMillis();

        try {
            deleteOldFiles(new File(context.getCacheDir(), "logs"), now - CACHE_MAX_AGE_MS, true);
        } catch (Exception ignored) { }

        try {
            File workDir = new File(FileStructure.getWorkFilesDir(context));
            keepNewest(workDir, "takirus.log.", LOGBACK_KEEP);
        } catch (Exception ignored) { }

        try {
            deleteOldFiles(new File(context.getFilesDir(), "tdlib"),
                    now - TDLIB_MAX_AGE_MS, false);
        } catch (Exception ignored) { }
    }

    /** Removes files older than the cutoff; directories are deleted recursively. */
    private static void deleteOldFiles(File dir, long cutoff, boolean recursiveDirs) {
        File[] files = dir.listFiles();
        if (files == null) return;

        for (File file : files) {
            if (file.isDirectory()) {
                if (recursiveDirs) {
                    deleteOldFiles(file, cutoff, true);
                    File[] left = file.listFiles();
                    if (left != null && left.length == 0) file.delete();
                }
                continue;
            }
            if (file.lastModified() < cutoff) file.delete();
        }
    }

    /** Keeps the newest {@code keep} files whose name starts with the prefix. */
    private static void keepNewest(File dir, final String prefix, int keep) {
        File[] files = dir.listFiles();
        if (files == null) return;

        File[] matching = Arrays.stream(files)
                .filter(file -> file.isFile() && file.getName().startsWith(prefix))
                .sorted(new Comparator<File>() {
                    @Override public int compare(File a, File b) {
                        return Long.compare(b.lastModified(), a.lastModified());
                    }
                })
                .toArray(File[]::new);

        for (int i = keep; i < matching.length; i++) {
            matching[i].delete();
        }
    }
}
