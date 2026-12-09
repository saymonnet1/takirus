package com.takirus.wmotiondetector.motiondetector.Detector;

import android.content.Context;
import android.graphics.SurfaceTexture;
import android.hardware.Camera;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Timer;
import java.util.TimerTask;

import com.takirus.common.Helper;
import com.takirus.framework.common.Log;
import com.takirus.framework.interfaces.ILogger;
import com.takirus.wmotiondetector.motiondetector.Common.RawPicture;
import com.takirus.wmotiondetector.motiondetector.Mediator.IGetCameraProp;
import com.takirus.wmotiondetector.motiondetector.Mediator.IGetRawPciture;
import com.takirus.wmotiondetector.motiondetector.Mediator.MediatorMD;
import com.takirus.wmotiondetector.motiondetector.Preferences.PreferencesHelper;

/**
 * Background camera driver for Camera1 API.
 *
 * Previous implementation inherited from SurfaceView and pushed an overlay
 * window (TYPE_APPLICATION_OVERLAY) so that Camera had a real surface to
 * render into. That approach does not reliably keep delivering frames when
 * the screen is off, and it depends on SYSTEM_ALERT_WINDOW.
 *
 * This version uses a GL-less SurfaceTexture in place of any window. The
 * camera still thinks it has a preview sink, but the frames never touch the
 * display. That is the standard trick for background Camera1 capture and it
 * keeps working with the screen off, as long as a PARTIAL_WAKE_LOCK is held.
 *
 * A monitor task restarts the camera if no frames arrive for FRAME_TIMEOUT_MS
 * (some OEM firmwares silently stop the preview stream on screen-off).
 */
public class SurfaceViewExt implements IGetRawPciture, IGetCameraProp {

    private static final ILogger logger = Log.Instance();

    private static final long FRAME_TIMEOUT_MS = 10_000L;
    private static final long MONITOR_INTERVAL_MS = 5_000L;

    private final Context _context;
    private final List<RawPicture> _rawPictures;

    private CameraParameters _params;
    private volatile Camera _camera;
    private SurfaceTexture _surfaceTexture;
    private volatile Camera.Parameters _cachedParams;
    /** Kept after the camera is released so settings can still list sizes. */
    private volatile Camera.Parameters _lastParams;

    private android.os.HandlerThread _cameraThread;
    private android.os.Handler _cameraHandler;

    private volatile long _lastFrameTime = 0L;
    private volatile long _openedAt = 0L;
    private volatile int _frameCounter = 0;
    private volatile int _settleRemaining = 0;

    private Timer _monitorTimer;
    private MonitorTask _monitorTask;

    private volatile int _previewH = 0;
    private volatile int _previewW = 0;

    public SurfaceViewExt(Context context, CameraParameters param) {
        _context = context;
        _params = param;
        _rawPictures = Collections.synchronizedList(new ArrayList<RawPicture>());

        _cameraThread = new android.os.HandlerThread("d2s-camera");
        _cameraThread.start();
        _cameraHandler = new android.os.Handler(_cameraThread.getLooper());

        MediatorMD.registerGetRawPciture(this);
        MediatorMD.setCameraProp(this);

        openCamera(param);
        startMonitor();
    }

    //region camera lifecycle

    private void openCamera(final CameraParameters param) {
        _cameraHandler.post(new Runnable() {
            @Override public void run() { openCameraWork(param); }
        });
    }

    private void restartCamera() {
        _cameraHandler.post(new Runnable() {
            @Override public void run() {
                logger.info("Restarting camera (last frame " +
                        (Calendar.getInstance().getTimeInMillis() - _lastFrameTime) + " ms ago)");
                closeCameraWork();
                _lastFrameTime = 0L;
                _openedAt = 0L;
                openCameraWork(_params);
            }
        });
    }

    /** The detector's live camera, so the torch command can reach it. */
    private static java.lang.ref.WeakReference<SurfaceViewExt> sCurrent =
            new java.lang.ref.WeakReference<>(null);

    public static SurfaceViewExt current() {
        return sCurrent.get();
    }

    /**
     * Switches the flash of the open camera. Returns false when the camera is
     * closed or has no flash, so the caller can fall back to the system torch.
     */
    public boolean setTorch(boolean on) {
        Camera camera = _camera;
        if (camera == null) return false;
        try {
            Camera.Parameters p = camera.getParameters();
            List<String> modes = p.getSupportedFlashModes();
            if (modes == null || modes.isEmpty()) return false;

            String wanted = on
                    ? Camera.Parameters.FLASH_MODE_TORCH
                    : Camera.Parameters.FLASH_MODE_OFF;
            if (!modes.contains(wanted)) return false;

            p.setFlashMode(wanted);
            camera.setParameters(p);
            return true;
        } catch (Exception e) {
            logger.warn("cannot set flash mode: " + e.getMessage());
            return false;
        }
    }

    private void openCameraWork(CameraParameters parm) {
        if (parm == null) return;
        closeCameraWork();

        try {
            _camera = parm.camIdx == 0 ? openBackCamera(parm) : openFrontCamera(parm);
            if (_camera == null) {
                logger.error("Cannot open camera, idx=" + parm.camIdx);
                return;
            }

            _cachedParams = _camera.getParameters();
            applyCameraFix(_camera);
            _lastParams = _cachedParams;

            _surfaceTexture = new SurfaceTexture(0);
            _camera.setPreviewTexture(_surfaceTexture);
            _camera.setPreviewCallback(new Camera.PreviewCallback() {
                @Override
                public void onPreviewFrame(byte[] data, Camera camera) {
                    SurfaceViewExt.this.onPreviewFrame(data, camera);
                }
            });
            _camera.startPreview();

            // AE/AWB need a moment on many phones: drop the first frames before
            // the detector or a one-shot capture sees them.
            _settleRemaining = PreferencesHelper.getEffectiveSettleFrames();
            _openedAt = Calendar.getInstance().getTimeInMillis();
            _lastFrameTime = _openedAt;
            sCurrent = new java.lang.ref.WeakReference<>(this);
            if (PreferencesHelper.getFlashOn()) setTorch(true);
            logger.info("Camera started, preview size " + _previewW + "x" + _previewH);
            MediatorMD.OnCameraStartted(true);
        } catch (Exception e) {
            logger.error(e);
            closeCameraWork();
        }
    }

    private void closeCameraWork() {
        sCurrent = new java.lang.ref.WeakReference<>(null);
        if (_camera != null) {
            try { _camera.setPreviewCallback(null); } catch (Exception ignored) { }
            try { _camera.stopPreview(); } catch (Exception ignored) { }
            try { _camera.release(); } catch (Exception ignored) { }
            _camera = null;
        }
        if (_surfaceTexture != null) {
            try { _surfaceTexture.release(); } catch (Exception ignored) { }
            _surfaceTexture = null;
        }
        // While the camera is released nothing is being delivered, so the frame
        // path must not hand out a stale size (and must not queue pictures).
        _previewW = 0;
        _previewH = 0;
        _lastFrameTime = 0L;
        _openedAt = 0L;
        _cachedParams = null;
    }

    //region detection on/off

    /** Opens the camera again after {@link #stop()}. */
    public void start() {
        final android.os.Handler handler = _cameraHandler;
        if (handler == null) return;
        handler.post(new Runnable() {
            @Override public void run() {
                if (_camera == null) openCameraWork(_params);
            }
        });
    }

    /** Releases the camera; this object stays usable for settings and restart. */
    public void stop() {
        final android.os.Handler handler = _cameraHandler;
        if (handler == null) return;
        handler.post(new Runnable() {
            @Override public void run() { closeCameraWork(); }
        });
    }

    /** Runs one autofocus cycle and calls back even when the camera cannot focus. */
    public void autoFocus(final Runnable onDone) {
        final Camera camera = _camera;
        final android.os.Handler handler = _cameraHandler;
        if (camera == null || handler == null) {
            if (onDone != null) onDone.run();
            return;
        }

        final java.util.concurrent.atomic.AtomicBoolean answered =
                new java.util.concurrent.atomic.AtomicBoolean(false);
        final Runnable complete = new Runnable() {
            @Override public void run() {
                if (answered.compareAndSet(false, true) && onDone != null) onDone.run();
            }
        };

        handler.post(new Runnable() {
            @Override public void run() {
                try {
                    camera.autoFocus(new Camera.AutoFocusCallback() {
                        @Override public void onAutoFocus(boolean success, Camera cam) {
                            complete.run();
                        }
                    });
                } catch (Exception e) {
                    complete.run();
                }
            }
        });
        // Never wait forever: a dark scene may not reach focus at all.
        handler.postDelayed(complete, 1500L);
    }

    public boolean isStarted() { return _camera != null; }

    //endregion

    public void onDestroy() {
        stopMonitor();
        try {
            MediatorMD.setCameraProp(null);
            MediatorMD.registerGetRawPciture(null);
        } catch (Exception ignored) { }

        if (_cameraHandler != null) {
            _cameraHandler.post(new Runnable() {
                @Override public void run() { closeCameraWork(); }
            });
        }
        if (_cameraThread != null) {
            _cameraThread.quitSafely();
            _cameraThread = null;
        }
        _cameraHandler = null;
    }

    //endregion

    //region monitor

    private void startMonitor() {
        _monitorTask = new MonitorTask();
        _monitorTimer = new Timer("d2s-camera-monitor", true);
        _monitorTimer.schedule(_monitorTask, MONITOR_INTERVAL_MS, MONITOR_INTERVAL_MS);
    }

    private void stopMonitor() {
        if (_monitorTimer != null) _monitorTimer.cancel();
        _monitorTimer = null;
        _monitorTask = null;
    }

    private class MonitorTask extends TimerTask {
        @Override
        public void run() {
            try {
                // A released camera is not a stalled camera: never restart it
                // while detection is switched off.
                if (!PreferencesHelper.GetIsActive()) return;

                long now = Calendar.getInstance().getTimeInMillis();
                if (_lastFrameTime == 0L) {
                    if (_openedAt > 0L && now - _openedAt > FRAME_TIMEOUT_MS) {
                        logger.warn("Camera opened but no frames within " + FRAME_TIMEOUT_MS + " ms");
                        restartCamera();
                    }
                } else if (now - _lastFrameTime > FRAME_TIMEOUT_MS) {
                    logger.warn("No camera frames for " + (now - _lastFrameTime) + " ms");
                    restartCamera();
                }
            } catch (Exception e) {
                logger.error(e);
            }
        }
    }

    //endregion

    //region frame intake

    @Override
    public void GetRawPicture(RawPicture p, boolean isSmallPict) {
        if (_previewH == 0 || _previewW == 0) {
            if (_openedAt > 0L &&
                    Calendar.getInstance().getTimeInMillis() - _openedAt > FRAME_TIMEOUT_MS) {
                restartCamera();
            }
            return;
        }

        p.h = _previewH;
        p.w = _previewW;
        p.angle = CameraPropHelper.getAngle(PreferencesHelper.getCameraAngleIdx());

        synchronized (_rawPictures) {
            // One pending request is enough: stacking the same picture would
            // only process the same frame twice and grow without a bound when
            // the camera stops delivering.
            if (_rawPictures.isEmpty()) _rawPictures.add(p);
        }
    }

    private void onPreviewFrame(byte[] data, Camera camera) {
        if (data == null) return;

        _lastFrameTime = Calendar.getInstance().getTimeInMillis();
        _frameCounter++;
        if (_frameCounter % 100 == 0) {
            logger.info("camera frames received: " + _frameCounter);
        }

        if (_settleRemaining > 0) {
            _settleRemaining--;
            return;
        }

        RawPicture c;
        synchronized (_rawPictures) {
            c = _rawPictures.isEmpty() ? null : _rawPictures.remove(0);
        }
        if (c == null) return;

        try {
            // The preview size is fixed when the camera is opened; asking the
            // camera for its parameters here costs a binder round-trip on every
            // single frame and was the hottest call in this path.
            c.data = data;
            c.h = _previewH;
            c.w = _previewW;
            c.NotifyNewData();
        } catch (Exception e) {
            Helper.Ex2Log(e);
        }
    }

    //endregion

    //region props

    @Override
    public void SendCameraProp(String msgId, String prop) {
        // No transport in this build. SettingsActivity reads props synchronously
        // through GetCameraProps().
    }

    @Override
    public CamearaProps GetCameraProps(String prop) {
        try {
            if ("camera".equals(prop)) return CameraPropHelper.getPropsCamera();
            if ("angle".equals(prop))  return CameraPropHelper.getPropsCameraAngle();
            if ("size".equals(prop))
                return CameraPropHelper.getPropsCameraSize(
                        _cachedParams != null ? _cachedParams : _lastParams);
        } catch (Exception e) {
            Helper.Ex2Log(e);
        }
        return new CamearaProps();
    }

    //endregion

    //region camera open helpers

    private Camera openBackCamera(CameraParameters parm) {
        Camera cam = null;
        Camera.CameraInfo info = new Camera.CameraInfo();
        int count = Camera.getNumberOfCameras();
        for (int i = 0; i < count; i++) {
            Camera.getCameraInfo(i, info);
            if (info.facing == Camera.CameraInfo.CAMERA_FACING_BACK) {
                try {
                    cam = Camera.open(i);
                    setPreviewSize(cam, parm.sizeIdx);
                    setCameraInfinityFocus(cam);
                } catch (RuntimeException e) {
                    Helper.Ex2Log(e);
                }
                break;
            }
        }
        return cam;
    }

    private Camera openFrontCamera(CameraParameters parm) {
        Camera cam = null;
        Camera.CameraInfo info = new Camera.CameraInfo();
        int count = Camera.getNumberOfCameras();
        for (int i = 0; i < count; i++) {
            Camera.getCameraInfo(i, info);
            if (info.facing == Camera.CameraInfo.CAMERA_FACING_FRONT) {
                try {
                    cam = Camera.open(i);
                    setPreviewSize(cam, parm.sizeIdx);
                    setCameraInfinityFocus(cam);
                } catch (RuntimeException e) {
                    Helper.Ex2Log(e);
                }
                break;
            }
        }
        return cam;
    }

    private void setPreviewSize(Camera cam, int idx) {
        Camera.Parameters p = cam.getParameters();
        List<Camera.Size> sizes = p.getSupportedPreviewSizes();
        if (sizes == null || sizes.isEmpty()) return;

        int safeIdx = Math.max(0, Math.min(idx, sizes.size() - 1));
        Camera.Size pos = sizes.get(safeIdx);
        p.setPreviewSize(pos.width, pos.height);
        cam.setParameters(p);

        Camera.Size s = p.getPreviewSize();
        _previewH = s.height;
        _previewW = s.width;
    }

    /**
     * Neutral colour settings for phones whose firmware leaves a blue/green cast:
     * 50 Hz antibanding, automatic white balance and scene mode, no colour effect.
     */
    private void applyCameraFix(Camera cam) {
        if (!PreferencesHelper.getCameraFix()) return;
        try {
            Camera.Parameters p = cam.getParameters();

            List<String> antibanding = p.getSupportedAntibanding();
            if (antibanding != null && antibanding.contains(Camera.Parameters.ANTIBANDING_50HZ)) {
                p.setAntibanding(Camera.Parameters.ANTIBANDING_50HZ);
            }

            List<String> whiteBalance = p.getSupportedWhiteBalance();
            if (whiteBalance != null && whiteBalance.contains(Camera.Parameters.WHITE_BALANCE_AUTO)) {
                p.setWhiteBalance(Camera.Parameters.WHITE_BALANCE_AUTO);
            }

            List<String> scenes = p.getSupportedSceneModes();
            if (scenes != null && scenes.contains(Camera.Parameters.SCENE_MODE_AUTO)) {
                p.setSceneMode(Camera.Parameters.SCENE_MODE_AUTO);
            }

            List<String> effects = p.getSupportedColorEffects();
            if (effects != null && effects.contains(Camera.Parameters.EFFECT_NONE)) {
                p.setColorEffect(Camera.Parameters.EFFECT_NONE);
            }

            cam.setParameters(p);
            logger.info("camera fix applied: 50 Hz, auto WB, auto scene, no effect");
        } catch (Exception e) {
            logger.warn("camera fix failed: " + e.getMessage());
        }
    }

    private void setCameraInfinityFocus(Camera cam) {        Camera.Parameters p = cam.getParameters();
        List<String> fs = p.getSupportedFocusModes();
        if (fs == null) return;

        boolean isInfinity = false;
        String fInfinity = "";
        boolean isVideo = false;
        String fVideo = "";

        for (String f : fs) {
            if (f.toUpperCase().contains("INFINITY")) { isInfinity = true; fInfinity = f; }
            if (f.toUpperCase().contains("VIDEO"))    { isVideo = true; fVideo = f; }
        }

        try {
            if (isVideo)           { p.setFocusMode(fVideo);    cam.setParameters(p); }
            else if (isInfinity)   { p.setFocusMode(fInfinity); cam.setParameters(p); }
        } catch (Exception ignored) { }
    }

    public int getNV21size(int W, int H) {
        int yStride  = (int) Math.ceil(W / 16.0) * 16;
        int uvStride = (int) Math.ceil((yStride / 2) / 16.0) * 16;
        int ySize    = yStride * H;
        int uvSize   = uvStride * H / 2;
        return ySize + uvSize * 2;
    }

    //endregion
}

