package delta2.system.common;

import java.io.File;
import java.io.FileWriter;

/**
 * Minimal rotating text log for the diagnostic files under the work directory.
 *
 * The detector used to append to {@code motion.log} from three places at once
 * (heartbeat, frame counter, motion events) with no size limit, so the file
 * grew forever and every append was its own unsynchronised FileWriter. This
 * keeps one file, rotates it once past {@link #MAX_BYTES} and serialises writes.
 */
public final class FileLog {

    /** 512 KB is plenty for diagnostics; the previous file had no bound at all. */
    private static final long MAX_BYTES = 512L * 1024L;

    private static final Object LOCK = new Object();

    private FileLog() { }

    public static void append(String fileName, String line) {
        if (fileName == null || line == null) return;

        synchronized (LOCK) {
            try {
                File dir = new File(FileStructure.GetLogPathDir());
                if (!dir.exists() && !dir.mkdirs()) return;

                File file = new File(dir, fileName);
                if (file.length() > MAX_BYTES) {
                    File previous = new File(dir, fileName + ".1");
                    if (previous.exists()) previous.delete();
                    file.renameTo(previous);
                }

                try (FileWriter writer = new FileWriter(file, true)) {
                    writer.write(line);
                    writer.flush();
                }
            } catch (Exception ignored) {
                // Diagnostics must never break the detector.
            }
        }
    }
}
