package delta2.system.common;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.view.WindowManager;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

import delta2.system.framework.common.Log;
import delta2.system.framework.interfaces.ILogger;

public class Helper {

    private static final ILogger logger = Log.Instance();

    public static String GetMessageHeader(String moduleName, String moduleCode) {
        return String.format("%s [%s]\n-----------------------------------\n", moduleName, moduleCode);
    }

    //region workdir
    private static File _WorkDir;
    public static File getWorkDir() { return _WorkDir; }
    public static void setWorkDir(File f) { _WorkDir = f; }
    //endregion

    //region dt
    private static final SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
    public static String getNowDT() { return sdf.format(Calendar.getInstance().getTime()); }

    private static final SimpleDateFormat sdfFile = new SimpleDateFormat("yyyy_MM_dd_HH_mm_ss_SSS", Locale.US);
    public static String getNowDTFile() { return sdfFile.format(Calendar.getInstance().getTime()); }
    //endregion

    //region log helpers
    public static void Log(String tag, String msg) { logger.debug("%s : %s", tag, msg); }
    public static void Ex2Log(Throwable ex) { logger.error(ex); }
    //endregion

    public static String getWorkingTime(Context c, long time) {
        long ssInDay = 86400, hhInDay = 3600, mmInDay = 60;
        try {
            long wts = time / 1000;
            long dd = wts / ssInDay; wts -= dd * ssInDay;
            long hh = wts / hhInDay; wts -= hh * hhInDay;
            long mm = wts / mmInDay; wts -= mm * mmInDay;
            long ss = wts;

            StringBuilder res = new StringBuilder();
            if (dd > 0) res.append(String.format(Locale.US, "%s%s ", dd, c.getString(R.string.working_time_d)));
            if (hh > 0 || dd > 0) res.append(String.format(Locale.US, "%s%s ", (hh < 10 ? "0" : "") + hh, c.getString(R.string.working_time_h)));
            if (mm > 0 || hh > 0 || dd > 0) res.append(String.format(Locale.US, "%s%s ", (mm < 10 ? "0" : "") + mm, c.getString(R.string.working_time_m)));
            res.append(String.format(Locale.US, "%s%s ", (ss < 10 ? "0" : "") + ss, c.getString(R.string.working_time_s)));
            return res.toString();
        } catch (Exception ex) {
            return "";
        }
    }

    public static void showDialog(Context c, String capt, String msg) {
        try {
            AlertDialog.Builder b = new AlertDialog.Builder(c)
                    .setTitle(capt)
                    .setMessage(msg)
                    .setPositiveButton(android.R.string.yes, new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface dialog, int which) { }
                    })
                    .setIcon(android.R.drawable.ic_dialog_alert);
            AlertDialog dialog = b.create();
            dialog.getWindow().setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY);
            dialog.show();
        } catch (Exception e) {
            Helper.Ex2Log(e);
        }
    }
}

