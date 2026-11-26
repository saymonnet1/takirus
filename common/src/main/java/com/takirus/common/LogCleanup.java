package com.takirus.common;

import android.content.Context;

import java.io.File;

/**
 * Keeps the copies made for "get log" from filling the cache.
 *
 * The active log files are trimmed by their own rotation policies (logback keeps
 * nine archives, {@link FileLog} keeps nine as well); only the temporary upload
 * copies need a separate sweep.
 */
public final class LogCleanup {

    /** Copies are useful only while the upload runs. */
    private static final long CACHE_MAX_AGE_MS = 24L * 60L * 60L * 1000L;

    private LogCleanup() { }

    /** Deletes old upload copies; called before the next "get log" prepares new ones. */
    public static void runCache(Context context) {
        if (context == null) return;

        try {
            File dir = new File(context.getCacheDir(), "logs");
            long cutoff = System.currentTimeMillis() - CACHE_MAX_AGE_MS;
            deleteOld(dir, cutoff);
        } catch (Exception ignored) { }
    }

    private static void deleteOld(File dir, long cutoff) {
        File[] files = dir.listFiles();
        if (files == null) return;

        for (File file : files) {
            if (file.isDirectory()) {
                deleteOld(file, cutoff);
                File[] left = file.listFiles();
                if (left != null && left.length == 0) file.delete();
            } else if (file.lastModified() < cutoff) {
                file.delete();
            }
        }
    }
}
