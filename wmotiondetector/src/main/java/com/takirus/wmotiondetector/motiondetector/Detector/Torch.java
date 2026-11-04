package com.takirus.wmotiondetector.motiondetector.Detector;

import android.content.Context;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.util.Log;

import com.takirus.wmotiondetector.motiondetector.Preferences.PreferencesHelper;

/**
 * Camera flash / torch control.
 *
 * Two cases matter:
 *  - the detector is running and the camera is open: the flash mode has to be
 *    set on that camera, otherwise the torch command is ignored;
 *  - the camera is released: the system torch API is used, so the light can be
 *    switched without starting detection (and without holding the camera).
 */
public final class Torch {

    private static final String TAG = "takirus-torch";

    private Torch() { }

    /** True when the camera that the detector would use has a flash unit. */
    public static boolean isSupported(Context context) {
        if (context == null) return false;
        try {
            CameraManager manager =
                    (CameraManager) context.getSystemService(Context.CAMERA_SERVICE);
            if (manager == null) return false;

            String id = cameraId(context, manager);
            if (id == null) return false;

            Boolean hasFlash = manager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
            return Boolean.TRUE.equals(hasFlash);
        } catch (Exception e) {
            Log.w(TAG, "cannot read flash info: " + e.getMessage());
            return false;
        }
    }

    /**
     * Turns the light on or off and remembers the state, so a camera restart in
     * the middle of a detection session keeps the same lighting.
     *
     * @return true when the command was accepted by the hardware or by TDLib's
     *         camera session.
     */
    public static boolean setEnabled(Context context, boolean on) {
        if (context == null) return false;
        PreferencesHelper.setFlashOn(on);

        SurfaceViewExt camera = SurfaceViewExt.current();
        if (camera != null && camera.setTorch(on)) {
            return true;
        }

        // The camera is closed: ask the system torch instead of opening it, so the
        // detector can still be started later without a conflict.
        try {
            CameraManager manager =
                    (CameraManager) context.getSystemService(Context.CAMERA_SERVICE);
            if (manager == null) return false;
            String id = cameraId(context, manager);
            if (id == null) return false;
            manager.setTorchMode(id, on);
            return true;
        } catch (Exception e) {
            Log.w(TAG, "setTorchMode failed: " + e.getMessage());
            return false;
        }
    }

    /** Re-applies the saved state to a camera that has just been opened. */
    static void applyTo(CameraLike camera) {
        if (camera == null) return;
        if (PreferencesHelper.getFlashOn()) camera.setTorch(true);
    }

    /** The camera id the detector uses: 0 is the back camera, 1 the front one. */
    private static String cameraId(Context context, CameraManager manager) {
        int wanted = PreferencesHelper.getCameraIdx() == 1
                ? CameraCharacteristics.LENS_FACING_FRONT
                : CameraCharacteristics.LENS_FACING_BACK;
        try {
            for (String id : manager.getCameraIdList()) {
                Integer facing = manager.getCameraCharacteristics(id)
                        .get(CameraCharacteristics.LENS_FACING);
                if (facing != null && facing == wanted) return id;
            }
            String[] ids = manager.getCameraIdList();
            return ids.length > 0 ? ids[0] : null;
        } catch (Exception e) {
            return null;
        }
    }

    /** Small seam so the torch logic can be applied to the old camera API. */
    interface CameraLike {
        boolean setTorch(boolean on);
    }
}
