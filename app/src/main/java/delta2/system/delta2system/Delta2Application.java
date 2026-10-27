package delta2.system.delta2system;

import android.app.Application;
import android.util.Log;

import androidx.multidex.MultiDex;

import java.io.File;
import java.io.FileWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import delta2.system.common.FileStructure;
import delta2.system.framework.interfaces.ILogger;

public class Delta2Application extends Application {

    private static final String TAG = "d2s";

    protected ILogger logger = delta2.system.framework.common.Log.Instance();

    @Override
    public void onCreate() {
        super.onCreate();

        MultiDex.install(this);

        FileStructure.init(this);

        PreferencesHelper.SetContext(this);
        PreferencesHelper.init();

        delta2.system.framework.common.Log.Configure(
                PreferencesHelper.getLogLevel(),
                FileStructure.getWorkFilesDir(this));

        String[] paths = FileStructure.GetAllPaths();
        Log.i(TAG, "APP START base=" + paths[0]);
        Log.i(TAG, "APP START photos=" + paths[1]);
        Log.i(TAG, "APP START logs=" + paths[2]);

        writeAppStartLog(paths);

        logger.info("app started, logLevel=" + PreferencesHelper.getLogLevel()
                + ", photosDir=" + paths[1]);

        Thread.setDefaultUncaughtExceptionHandler(new CustomExHandler());
    }

    private void writeAppStartLog(String[] paths) {
        try {
            File logFile = new File(FileStructure.getLogDir(), "motion.log");
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US);
            try (FileWriter fw = new FileWriter(logFile, true)) {
                fw.write(sdf.format(new Date())
                        + " APP START photosDir=" + paths[1]
                        + " logsDir=" + paths[2]
                        + " basePath=" + paths[0]
                        + "\n");
                fw.flush();
            }
        } catch (Exception e) {
            Log.e(TAG, "cannot write APP START marker", e);
        }
    }

    public class CustomExHandler implements Thread.UncaughtExceptionHandler {
        @Override
        public void uncaughtException(Thread thread, Throwable ex) {
            logger.error("Uncaught exception in thread " + thread.getName(), ex);
        }
    }
}
