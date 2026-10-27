package delta2.system.wmotiondetector.motiondetector.Detector;

import android.content.Context;
import android.net.Uri;
import android.util.Log;

import java.io.File;
import java.io.FileWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import delta2.system.common.FileStructure;
import delta2.system.wmotiondetector.motiondetector.Preferences.PreferencesHelper;

/**
 * Persists a triggered motion frame.
 *
 *   <public>/Pictures/delta2system/motion_<ts>.jpg  — saved through MediaStore
 *                                                     (API 29+) or plain File
 *                                                     (API 26-28). Visible in
 *                                                     any gallery / file manager.
 *   <private>/delta2system/logs/motion.log          — one line per event, with
 *                                                     the photo Uri + size.
 *
 * There is deliberately no sidecar .txt anymore: the same information is
 * logged into motion.log so all diagnostics live in one place, and the user
 * only sees clean JPEGs in their gallery.
 */
public class SendPhoto {

    private static final String TAG = "d2s";

    private static final SimpleDateFormat FILE_TS =
            new SimpleDateFormat("yyyy_MM_dd_HH_mm_ss_SSS", Locale.US);
    private static final SimpleDateFormat HUMAN_TS =
            new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US);

    public static void Send(String msgId, Context context, byte[] jpg, String info, int h, int w) {
        Log.i(TAG, "SendPhoto.Send called, jpg.length="
                + (jpg == null ? "null" : jpg.length)
                + ", w=" + w + ", h=" + h);

        Date now = new Date();
        String displayName = "motion_" + FILE_TS.format(now) + ".jpg";

        if (jpg == null || jpg.length == 0) {
            Log.e(TAG, "SendPhoto.Send: empty jpg payload");
            appendLog("MOTION SAVE FAILED reason=empty-jpg info=" + info);
            return;
        }

        Uri uri = FileStructure.savePhotoToPublic(context, displayName, jpg);

        if (uri == null) {
            Log.e(TAG, "SendPhoto.Send: savePhotoToPublic returned null");
            appendLog("MOTION SAVE FAILED reason=savePhotoToPublic-null info=" + info);
            return;
        }

        String rotation = String.valueOf(
                CameraPropHelper.getAngle(PreferencesHelper.getCameraAngleIdx()));

        Log.i(TAG, "Photo saved: " + uri + " size=" + jpg.length);

        appendLog("MOTION SAVED"
                + " uri=" + uri
                + " size=" + jpg.length
                + " w=" + w
                + " h=" + h
                + " rotation=" + rotation
                + " info=" + info);
    }

    private static void appendLog(String text) {
        try {
            File logFile = new File(FileStructure.getLogDir(), "motion.log");
            try (FileWriter fw = new FileWriter(logFile, true)) {
                fw.write(HUMAN_TS.format(new Date()) + " " + text + "\n");
                fw.flush();
            }
        } catch (Exception e) {
            Log.e(TAG, "cannot append motion.log", e);
        }
    }
}

