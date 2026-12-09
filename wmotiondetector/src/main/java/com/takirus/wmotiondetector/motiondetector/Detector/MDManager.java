package com.takirus.wmotiondetector.motiondetector.Detector;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.util.Log;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.Timer;
import java.util.TimerTask;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;

import com.takirus.common.FileLog;
import com.takirus.common.messages.MessageBus;
import com.takirus.framework.common.MessageFactory;
import com.takirus.common.Helper;
import com.takirus.framework.interfaces.ILogger;
import com.takirus.wmotiondetector.motiondetector.Common.RawPicture;
import com.takirus.wmotiondetector.motiondetector.Mediator.ICommandExcecuted;
import com.takirus.wmotiondetector.motiondetector.Mediator.IGetRawPictureCallback;
import com.takirus.wmotiondetector.motiondetector.Mediator.MediatorMD;
import com.takirus.wmotiondetector.motiondetector.Preferences.PreferencesHelper;

public class MDManager implements IGetRawPictureCallback, ICommandExcecuted {

    private static final String TAG = "d2s";
    private static final ILogger logger = com.takirus.framework.common.Log.Instance();

    private static final SimpleDateFormat HUMAN_TS =
            new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US);

    private final Context mContext;
    private volatile SurfaceViewExt mMDCamera;
    private final MD mMD;
    private final RawPicture _current;

    private Timer mTimer;
    private MDManagerTimerTask mTimerTask;
    private long timerInterval = 0;

    /**
     * Frame analysis and JPEG encoding must not run on the camera callback
     * thread: a 640x480 encode plus a disk write there drops frames and stalls
     * the preview.
     */
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final AtomicBoolean workerBusy = new AtomicBoolean(false);

    private int moveCnt = 0;
    private long lastSave = 0;
    private volatile long frameCounter = 0;

    /** Mirror of IS_ACTIVE, so the camera is opened/closed only on edges. */
    private volatile boolean detectionActive;

    /** A frame requested by "photo" while detection is off. */
    private volatile RawPicture captureTarget;
    private final Handler captureHandler = new Handler(Looper.getMainLooper());

    private enum en_detect_mun { none, first, detect }
    private en_detect_mun mDetectNum = en_detect_mun.none;

    public MDManager(Context context) {
        mContext = context;
        _current = new RawPicture(this);
        mMD = new MD();

        MediatorMD.registerCommandExcecuted(this);
        MediatorMD.setManager(this);

        detectionActive = PreferencesHelper.GetIsActive();
        MediatorMD.SetActive(detectionActive);

        Log.i(TAG, "MDManager created, detectionActive=" + detectionActive
                + ", delta=" + PreferencesHelper.getDelta()
                + ", frameInterval=" + PreferencesHelper.getEffectiveFrameInterval()
                + ", savePhoto=" + PreferencesHelper.getSavePhoto());

        if (detectionActive) openCamera();
        timerStart();
    }

    public void onDestroy() {
        Log.i(TAG, "MDManager destroyed, total frames processed=" + frameCounter);
        detectionActive = false;
        MediatorMD.SetActive(false);
        timerStop();
        worker.shutdownNow();
        try { MediatorMD.unregisterCommandExcecuted(this); } catch (Exception ignored) { }
        MediatorMD.setManager(null);
        captureTarget = null;
        stopCamera();
        mMD.onDestroy();
    }

    public long getFrameCount() { return frameCounter; }

    /**
     * Delivers one frame. With detection on the camera is already running; with
     * detection off it is opened for this shot and released right after it.
     */
    public void captureOnce(RawPicture picture) {
        if (picture == null) return;
        if (detectionActive) {
            captureWithFocus(picture);
            return;
        }
        captureTarget = picture;
        if (mMDCamera == null) {
            openCamera();
        } else if (!mMDCamera.isStarted()) {
            // Detection off keeps the wrapper alive with a released camera.
            mMDCamera.start();
        }
        logger.info("one-shot capture requested");
        oneShotLog("requested");
    }

    /** Diagnostics for the one-shot path, visible in "get log". */
    private static void oneShotLog(String stage) {
        FileLog.append("motion.log", HUMAN_TS.format(new Date())
                + " one-shot capture: " + stage + "\n");
    }

    /** Called from the frame timer: hands the pending capture to the camera. */
    private void captureTick() {
        final RawPicture target = captureTarget;
        if (target == null) return;
        if (mMDCamera == null || !mMDCamera.isStarted()) return;

        captureTarget = null;
        captureWithFocus(target);
        oneShotLog("frame requested");

        // The surface needs a moment to deliver the frame; release the camera then.
        captureHandler.postDelayed(new Runnable() {
            @Override public void run() {
                if (!detectionActive) {
                    stopCamera();
                    Log.i(TAG, "camera released after a one-shot capture");
                    oneShotLog("camera released");
                }
            }
        }, 2000);
    }

    /** Focus first when the option is on, then hand the frame to the caller. */
    private void captureWithFocus(final RawPicture target) {
        if (target == null) return;
        if (!PreferencesHelper.getAutoFocus() || mMDCamera == null) {
            MediatorMD.GetRawPciture(target, false);
            return;
        }
        mMDCamera.autoFocus(new Runnable() {
            @Override public void run() {
                MediatorMD.GetRawPciture(target, false);
            }
        });
    }

    private void stopCamera() {        if (mMDCamera != null) mMDCamera.onDestroy();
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
        long interval = Math.max(50, PreferencesHelper.getEffectiveFrameInterval());
        timerInterval = interval;
        mTimer.schedule(mTimerTask, 1000, interval);
        Log.i(TAG, "MD timer started, interval=" + interval + " ms");
    }

    private void timerStop() {
        if (mTimer != null) mTimer.cancel();
        mTimer = null;
        mTimerTask = null;
    }

    /**
     * Called on the camera callback thread. Only copies the frame and hands it
     * to the worker: the camera thread must stay free to deliver the next one.
     */
    @Override
    public void OnGetRawPicture() {
        if (!PreferencesHelper.GetIsActive()) return;

        if (_current.data == null || _current.w <= 0 || _current.h <= 0) {
            Log.w(TAG, "OnGetRawPicture: invalid frame, data="
                    + (_current.data == null ? "null" : _current.data.length)
                    + ", w=" + _current.w + ", h=" + _current.h);
            return;
        }

        // Drop the frame if the previous one is still being analysed: keeping a
        // bounded pipeline is what stops the queue from growing when analysis is
        // slower than the frame interval.
        if (!workerBusy.compareAndSet(false, true)) return;

        final byte[] frame = _current.getDataCopy();
        final int w = _current.w;
        final int h = _current.h;
        final int angle = _current.angle;
        final String msgId = _current.msgId;

        if (frame == null) {
            workerBusy.set(false);
            return;
        }

        try {
            worker.execute(new Runnable() {
                @Override public void run() {
                    try {
                        processFrame(frame, w, h, angle, msgId);
                    } finally {
                        workerBusy.set(false);
                    }
                }
            });
        } catch (RejectedExecutionException e) {
            workerBusy.set(false);
        }
    }

    private void processFrame(byte[] data, int w, int h, int angle, String msgId) {
        try {
            frameCounter++;
            if (frameCounter % 100 == 0) {
                String line = HUMAN_TS.format(new Date())
                        + " frames received: " + frameCounter
                        + ", active=" + PreferencesHelper.GetIsActive()
                        + ", delta=" + PreferencesHelper.getDelta()
                        + ", cameraAlive=" + (mMDCamera != null)
                        + "\n";
                FileLog.append("motion.log", line);
                Log.i(TAG, "MD frames processed: " + frameCounter);
            }

            int delta = mMD.chkImg(data, w, h, angle);
            int threshold = PreferencesHelper.getDelta();

            if (delta >= threshold) {
                if (mDetectNum == en_detect_mun.none) mDetectNum = en_detect_mun.first;
                else if (mDetectNum == en_detect_mun.first) mDetectNum = en_detect_mun.detect;

                if (mDetectNum == en_detect_mun.detect) {
                    long intervalSec = PreferencesHelper.getMinSaveIntervalSec();
                    long now = Calendar.getInstance().getTimeInMillis();
                    if (intervalSec == 0 || (now - lastSave) / 1000 >= intervalSec) {
                        lastSave = now;
                        String addInfo = String.format("∆ = %s", mMD.GetDelta());
                        Log.i(TAG, "MOTION TRIGGERED, delta=" + mMD.GetDelta()
                                + ", withoutMask=" + mMD.GetDeltaAll()
                                + ", angle=" + angle
                                + ", savePhoto=" + PreferencesHelper.getSavePhoto());
                        FileLog.append("motion.log", HUMAN_TS.format(new Date())
                                + " motion: delta=" + mMD.GetDelta()
                                + ", withoutMask=" + mMD.GetDeltaAll()
                                + ", threshold=" + threshold
                                + ", mask=" + MaskOverlay.summary(GridMask.getRects())
                                + ", angle=" + angle + "\n");

                        byte[] jpg = RawPicture.toJpg(data, w, h, angle);
                        // Nothing is written to the gallery: the frame goes to the
                        // chat and is removed from disk after delivery.
                        publishMotionPhoto(jpg, addInfo);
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

    /**
     * Motion frames are also pushed to transports: the detector exists to show
     * what happened, not only to write files on the device.
     */
    private void publishMotionPhoto(byte[] jpg, String info) {
        if (jpg == null || jpg.length == 0) {
            FileLog.append("motion.log", "MOTION PUBLISH skipped: empty jpeg\n");
            return;
        }
        try {
            String caption = Helper.getNowDT() + " " + info;
            FileLog.append("motion.log", "MOTION PUBLISH size=" + jpg.length
                    + " senders=" + MessageBus.senderCount() + " caption=" + caption + "\n");
            MessageBus.publish(MessageFactory.GetMessageSendPhoto(jpg, caption));
        } catch (Exception e) {
            logger.error(e);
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

        // Settings can change while the detector runs: pick the new interval up
        // without waiting for a restart.
        long wantedInterval = Math.max(50, PreferencesHelper.getEffectiveFrameInterval());
        if (wantedInterval != timerInterval) {
            Log.i(TAG, "frame interval changed to " + wantedInterval + " ms");
            timerStart();
        }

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
                captureTick();
                if (detectionActive)
                    MediatorMD.GetRawPciture(mMDManager._current, true);
            } catch (Exception e) {
                Helper.Ex2Log(e);
            }
        }
    }
}
