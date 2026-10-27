package delta2.system.common;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.media.MediaScannerConnection;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Central place that owns all on-disk paths used by delta2system.
 *
 * Storage split:
 *   - Logs and diagnostic files stay in app-private storage, so the user is
 *     not bothered with them:
 *       API 26-29: /sdcard/delta2system/logs/
 *       API 30+  : /sdcard/Android/data/<pkg>/files/delta2system/logs/
 *
 *   - Photos go to the PUBLIC Pictures bucket so any gallery / file manager
 *     can find them:
 *       API 29+ : MediaStore.Images with RELATIVE_PATH="Pictures/delta2system"
 *       API 26-28: /sdcard/Pictures/delta2system/ via File API
 *     On API 29+ MediaStore is used so that no storage permission is needed
 *     and the file survives uninstall.
 */
public class FileStructure {

    private static final String TAG = "d2s";
    private static final String _D2S_DIR = "/delta2system/";
    private static final String _PHOTOS_SUBDIR = "photos/";
    private static final String _LOGS_SUBDIR = "logs/";
    private static final String _FILES_SUBDIR = "files/";
    private static final String _PUBLIC_ALBUM = "delta2system";

    private static Context appContext;

    private static String basePath;
    private static String photosPath;
    private static String logsPath;
    private static String filesPath;

    public static synchronized void init(Context c) {
        if (c != null) appContext = c.getApplicationContext();
        resolvePaths();

        createIfNeed(basePath);
        createIfNeed(photosPath);
        createIfNeed(logsPath);
        createIfNeed(filesPath);

        Log.i(TAG, "FileStructure.init base=" + basePath);
        Log.i(TAG, "FileStructure.init photos(private)=" + photosPath);
        Log.i(TAG, "FileStructure.init logs=" + logsPath);
        Log.i(TAG, "FileStructure.init files=" + filesPath);
        Log.i(TAG, "FileStructure.init publicPhotos=" + getPublicPhotosDisplayPath());

        writeStartupMarker();
    }

    private static void writeStartupMarker() {
        try {
            File startup = new File(logsPath, "startup.txt");
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US);
            try (FileWriter fw = new FileWriter(startup, true)) {
                fw.write("=== startup " + sdf.format(new Date()) + " ===\n");
                fw.write("basePath="        + basePath + "\n");
                fw.write("logsPath="        + logsPath + "\n");
                fw.write("filesPath="       + filesPath + "\n");
                fw.write("publicPhotos="    + getPublicPhotosDisplayPath() + "\n");
                fw.flush();
            }
            Log.i(TAG, "startup marker written: " + startup.getAbsolutePath());
        } catch (Exception e) {
            Log.e(TAG, "cannot write startup marker", e);
        }
    }

    private static void resolvePaths() {
        File external = null;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (appContext != null) external = appContext.getExternalFilesDir(null);
        } else {
            external = Environment.getExternalStorageDirectory();
        }

        if (external == null && appContext != null) external = appContext.getFilesDir();
        if (external == null) external = Environment.getDataDirectory();

        basePath   = external.getAbsolutePath() + _D2S_DIR;
        photosPath = basePath + _PHOTOS_SUBDIR;
        logsPath   = basePath + _LOGS_SUBDIR;
        filesPath  = basePath + _FILES_SUBDIR;
    }

    public static String GetLogPathDir() {
        if (logsPath == null) {
            resolvePaths();
            createIfNeed(logsPath);
        }
        return logsPath;
    }

    /**
     * App-private photos directory. Only used as a fallback / for internal
     * bookkeeping. Public photos go through savePhotoToPublic().
     */
    public static String getPhotosDir() {
        if (photosPath == null) {
            resolvePaths();
            createIfNeed(photosPath);
        }
        return photosPath;
    }

    public static String getLogDir() {
        return GetLogPathDir();
    }

    public static String getFilesDirPath() {
        if (filesPath == null) {
            resolvePaths();
            createIfNeed(filesPath);
        }
        return filesPath;
    }

    public static String getBasePath() {
        if (basePath == null) {
            resolvePaths();
            createIfNeed(basePath);
        }
        return basePath;
    }

    public static String[] GetAllPaths() {
        return new String[] {
                getBasePath(),
                getLogDir(),
                getFilesDirPath(),
                getPublicPhotosDisplayPath()
        };
    }

    /**
     * Path used by the app for display purposes. On API 29+ this is a
     * relative "album" name inside MediaStore; on lower API it is the full
     * absolute path of the public directory.
     */
    public static String getPublicPhotosDisplayPath() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return Environment.DIRECTORY_PICTURES + "/" + _PUBLIC_ALBUM + " (MediaStore)";
        }
        File dir = new File(Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_PICTURES), _PUBLIC_ALBUM);
        return dir.getAbsolutePath();
    }

    /**
     * Saves the JPEG to the public Pictures album. Returns the resulting
     * Uri, or null on failure.
     *
     * On API 29+ this writes through MediaStore so no storage permission is
     * required and the file is visible in the system gallery.
     * On API 26-28 it writes to /sdcard/Pictures/delta2system/.
     */
    public static Uri savePhotoToPublic(Context context, String displayName, byte[] jpg) {
        if (context == null || jpg == null || jpg.length == 0 || displayName == null) {
            Log.e(TAG, "savePhotoToPublic: invalid arguments");
            return null;
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return saveViaMediaStore(context, displayName, jpg);
        } else {
            return saveViaFile(displayName, jpg);
        }
    }

    private static Uri saveViaMediaStore(Context context, String displayName, byte[] jpg) {
        Uri uri = null;
        OutputStream os = null;
        try {
            ContentResolver resolver = context.getContentResolver();
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.Images.Media.DISPLAY_NAME, displayName);
            cv.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
            cv.put(MediaStore.Images.Media.RELATIVE_PATH,
                    Environment.DIRECTORY_PICTURES + "/" + _PUBLIC_ALBUM);
            cv.put(MediaStore.Images.Media.DATE_ADDED, System.currentTimeMillis() / 1000L);

            uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
            if (uri == null) {
                Log.e(TAG, "saveViaMediaStore: insert returned null");
                return null;
            }

            os = resolver.openOutputStream(uri);
            if (os == null) {
                Log.e(TAG, "saveViaMediaStore: openOutputStream returned null for " + uri);
                resolver.delete(uri, null, null);
                return null;
            }
            os.write(jpg);
            os.flush();

            Log.i(TAG, "saveViaMediaStore: " + uri + " size=" + jpg.length);
            return uri;
        } catch (Exception e) {
            Log.e(TAG, "saveViaMediaStore failed", e);
            if (uri != null) {
                try { context.getContentResolver().delete(uri, null, null); }
                catch (Exception ignored) { }
            }
            return null;
        } finally {
            if (os != null) {
                try { os.close(); } catch (Exception ignored) { }
            }
        }
    }

    private static Uri saveViaFile(String displayName, byte[] jpg) {
        try {
            File publicDir = new File(Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_PICTURES), _PUBLIC_ALBUM);
            if (!publicDir.exists() && !publicDir.mkdirs()) {
                Log.e(TAG, "saveViaFile: cannot create " + publicDir.getAbsolutePath());
                return null;
            }
            File out = new File(publicDir, displayName);
            try (FileOutputStream fos = new FileOutputStream(out)) {
                fos.write(jpg);
                fos.flush();
            }

            // On API 26-28 a plain file stays invisible to the gallery until it
            // is indexed; MediaStore handles this by itself from API 29.
            if (appContext != null) {
                try {
                    MediaScannerConnection.scanFile(appContext,
                            new String[]{out.getAbsolutePath()},
                            new String[]{"image/jpeg"}, null);
                } catch (Exception ignored) { }
            }

            Log.i(TAG, "saveViaFile: " + out.getAbsolutePath() + " size=" + jpg.length);
            return Uri.fromFile(out);
        } catch (Exception e) {
            Log.e(TAG, "saveViaFile failed", e);
            return null;
        }
    }

    public static String getWorkFilesDir(Context c) {
        try {
            return c.getFilesDir().getCanonicalPath();
        } catch (Exception e) {
            return getFilesDirPath();
        }
    }

    private static void createIfNeed(String path) {
        if (path == null) return;
        try {
            File dir = new File(path);
            if (!dir.exists() && !dir.mkdirs()) {
                Log.w(TAG, "cannot create dir: " + path);
            }
            File nomedia = new File(path, ".nomedia");
            if (!nomedia.exists()) nomedia.createNewFile();
        } catch (Exception e) {
            Log.e(TAG, "createIfNeed failed: " + path, e);
        }
    }
}

