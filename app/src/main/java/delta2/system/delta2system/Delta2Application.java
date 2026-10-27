package delta2.system.delta2system;

import android.app.Application;
import android.util.Log;

import androidx.multidex.MultiDex;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import delta2.system.common.FileLog;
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

        // GetAllPaths(): base, logs, files, public photos — keep the labels and
        // the indices in sync, they used to be shifted by one.
        String[] paths = FileStructure.GetAllPaths();
        Log.i(TAG, "APP START base=" + paths[0]);
        Log.i(TAG, "APP START logs=" + paths[1]);
        Log.i(TAG, "APP START files=" + paths[2]);
        Log.i(TAG, "APP START photos=" + paths[3]);

        writeAppStartLog(paths);

        logger.info("app started, logLevel=" + PreferencesHelper.getLogLevel()
                + ", photosDir=" + paths[3]);

        Thread.setDefaultUncaughtExceptionHandler(new CustomExHandler());
    }

    private void writeAppStartLog(String[] paths) {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US);
        FileLog.append("motion.log", sdf.format(new Date())
                + " APP START base=" + paths[0]
                + " logs=" + paths[1]
                + " files=" + paths[2]
                + " photos=" + paths[3]
                + "\n");
    }

    public class CustomExHandler implements Thread.UncaughtExceptionHandler {
        @Override
        public void uncaughtException(Thread thread, Throwable ex) {
            logger.error("Uncaught exception in thread " + thread.getName(), ex);
            FileLog.append("motion.log",
                    new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
                            .format(new Date())
                            + " FATAL in " + thread.getName() + ": " + ex + "\n");
        }
    }
}
