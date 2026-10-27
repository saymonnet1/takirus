package delta2.system.wmotiondetector.motiondetector.Detector;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.util.Log;

import java.io.File;
import java.io.FileWriter;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.Timer;
import java.util.TimerTask;

import delta2.system.common.FileStructure;
import delta2.system.common.Helper;
import delta2.system.framework.interfaces.ILogger;
import delta2.system.wmotiondetector.motiondetector.Common.RawPicture;
import delta2.system.wmotiondetector.motiondetector.Mediator.ICommandExcecuted;
import delta2.system.wmotiondetector.motiondetector.Mediator.IGetRawPictureCallback;
import delta2.system.wmotiondetector.motiondetector.Mediator.MediatorMD;
import delta2.system.wmotiondetector.motiondetector.Preferences.PreferencesHelper;

public class MDManager implements IGetRawPictureCallback, ICommandExcecuted {

    private static final String TAG = "d2s";
    private static final ILogger logger = delta2.system.framework.common.Log.Instance();

    private static final SimpleDateFormat HUMAN_TS =
            new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US);

    private final Context mContext;
    private volatile SurfaceViewExt mMDCamera;
    private final MD mMD;
    private final RawPicture _current;

    private Timer mTimer;
    private MDManagerTimerTask mTimerTask;

    private int moveCnt = 0;
    private long lastSave = 0;
    private long frameCounter = 0;

    /** Mirror of IS_ACTIVE, so the camera is opened/closed only on edges. */
    private volatile boolean detectionActive;

    private enum en_detect_mun { none, first, detect }
    private en_detect_mun mDetectNum = en_detect_mun.none;

    public MDManager(Context context) {
        mContext = context;
        _current = new RawPicture(this);
        mMD = new MD();

        MediatorMD.registerCommandExcecuted(this);

        detectionActive = PreferencesHelper.GetIsActive();
        MediatorMD.SetActive(detectionActive);

        Log.i(TAG, "MDManager created, detectionActive=" + detectionActive
                + ", delta=" + PreferencesHelper.getDelta()
                + ", frameInterval=" + PreferencesHelper.getFrameInterval()
                + ", savePhoto=" + PreferencesHelper.getSavePhoto());

        if (detectionActive) openCamera();
        timerStart();
    }

    public void onDestroy() {
        Log.i(TAG, "MDManager destroyed, total frames processed=" + frameCounter);
        detectionActive = false;
        timerStop();
        try { MediatorMD.unregisterCommandExcecuted(this); } catch (Exception ignored) { }
        stopCamera();
        mMD.onDestroy();
    }

    public long getFrameCount() { return frameCounter; }

    private void stopCamera() {
        if (mMDCamera != null) mMDCamera.onDestroy();
        mMDCamera = null;
    }

    private void openCamera() {
        CameraParameters p = new CameraParameters();
        p.camIdx  = PreferencesHelper.getCameraIdx();
        p.sizeIdx = PreferencesHelper.getCameraSizeIdx();
        Log.i(TAG, "Opening camera, camIdx=" + p.camIdx + ", sizeIdx=" + p.sizeIdx);
        mMDCamera = new SurfaceViewExt(mContext, p);
    }

    private void timerStart() {
        timerStop();
        mTimer = new Timer("d2s-md-tick", true);
        mTimerTask = new MDManagerTimerTask(this);
        long interval = Math.max(50, PreferencesHelper.getFrameInterval());
        mTimer.schedule(mTimerTask, 1000, interval);
        Log.i(TAG, "MD timer started, interval=" + interval + " ms");
    }

    private void timerStop() {
        if (mTimer != null) mTimer.cancel();
        mTimer = null;
        mTimerTask = null;
    }

    @Override
    public void OnGetRawPicture() {
        try {
            if (!PreferencesHelper.GetIsActive()) return;

            if (_current.data == null || _current.w <= 0 || _current.h <= 0) {
                Log.w(TAG, "OnGetRawPicture: invalid frame, data="
                        + (_current.data == null ? "null" : _current.data.length)
                        + ", w=" + _current.w + ", h=" + _current.h);
                return;
            }

            frameCounter++;
            if (frameCounter % 100 == 0) {
                String line = HUMAN_TS.format(new Date())
                        + " frames received: " + frameCounter
                        + ", active=" + PreferencesHelper.GetIsActive()
                        + ", delta=" + PreferencesHelper.getDelta()
                        + ", cameraAlive=" + (mMDCamera != null)
                        + "\n";
                try (FileWriter fw = new FileWriter(
                        new File(FileStructure.getLogDir(), "motion.log"), true)) {
                    fw.write(line);
                    fw.flush();
                } catch (Exception ignored) { }
                Log.i(TAG, "MD frames processed: " + frameCounter);
            }

            int delta = mMD.chkImg(_current.data, _current.w, _current.h);
            int threshold = PreferencesHelper.getDelta();

            if (delta >= threshold) {
                if (mDetectNum == en_detect_mun.none) mDetectNum = en_detect_mun.first;
                else if (mDetectNum == en_detect_mun.first) mDetectNum = en_detect_mun.detect;

                if (mDetectNum == en_detect_mun.detect) {
                    long intervalSec = PreferencesHelper.getMinSaveIntervalSec();
                    long now = Calendar.getInstance().getTimeInMillis();
                    if (intervalSec == 0 || (now - lastSave) / 1000 >= intervalSec) {
                        lastSave = now;
                        String addInfo = "delta=" + delta + " (threshold=" + threshold + ")";
                        Log.i(TAG, "MOTION TRIGGERED, delta=" + mMD.GetDelta()
                                + ", savePhoto=" + PreferencesHelper.getSavePhoto());

                        if (PreferencesHelper.getSavePhoto()) {
                            SendPhoto.Send(_current.msgId, mContext, _current.getJpg(),
                                    addInfo, _current.h, _current.w);
                        } else {
                            logger.info("Photo save disabled, motion event logged only");
                        }
                    }
                    if (++moveCnt > 2) moveCnt = 0;
                }
            } else if (mDetectNum != en_detect_mun.none) {
                mDetectNum = en_detect_mun.none;
                moveCnt = 0;
            }
        } catch (Exception e) {
            Helper.Ex2Log(e);
        }
    }

    private final Handler mHandler = new Handler(Looper.getMainLooper()) {
        @Override
        public void handleMessage(Message message) {
            String command = String.valueOf(message.obj);
            if ("set camera".equals(command) || "set size".equals(command)) {
                Log.i(TAG, "Camera prop changed: " + command + " -> restarting camera");
                if (mMDCamera != null && mMDCamera.isStarted()) {
                    stopCamera();
                    openCamera();
                }
            }
        }
    };

    @Override
    public void OnCommandExcecuted(String comand) {
        mHandler.obtainMessage(0, comand).sendToTarget();
    }

    /**
     * Keeps the camera in sync with the detector switch.
     *
     * Stopping detection releases the camera (LED off, no battery drain) but
     * keeps this manager and the module alive: camera parameters, settings and
     * the preview plumbing survive, so detection can be switched back on — from
     * the UI or, later, from a transport module.
     */
    private void applyDetectionState() {
        boolean active = PreferencesHelper.GetIsActive();
        MediatorMD.SetActive(active);

        if (active != detectionActive) {
            detectionActive = active;
            Log.i(TAG, active ? "detection started" : "detection stopped");
            mDetectNum = en_detect_mun.none;
            moveCnt = 0;

            if (active) {
                if (mMDCamera == null) openCamera();
                else mMDCamera.start();
            } else {
                _current.data = null;
                mMD.reset();
                if (mMDCamera != null) mMDCamera.stop();
            }
            return;
        }

        // Recover if a previous start raced with a release.
        if (active && mMDCamera != null && !mMDCamera.isStarted()) mMDCamera.start();
    }

    private class MDManagerTimerTask extends TimerTask {
        private final MDManager mMDManager;
        MDManagerTimerTask(MDManager m) { mMDManager = m; }

        @Override
        public void run() {
            try {
                applyDetectionState();
                if (detectionActive)
                    MediatorMD.GetRawPciture(mMDManager._current, true);
            } catch (Exception e) {
                Helper.Ex2Log(e);
            }
        }
    }
}
