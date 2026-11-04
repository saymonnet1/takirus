package com.takirus.wmotiondetector.motiondetector.Detector;

import android.hardware.Camera;

import java.util.ArrayList;
import java.util.List;

import com.takirus.wmotiondetector.motiondetector.Preferences.PreferencesHelper;

public class CameraPropHelper {

    public static CamearaProps getProps(String p, Camera c) {
        if (c == null) return new CamearaProps();
        Camera.Parameters parm = c.getParameters();
        if ("camera".equals(p)) return getPropsCamera();
        if ("angle".equals(p))  return getPropsCameraAngle();
        if ("size".equals(p))   return getPropsCameraSize(parm);
        return new CamearaProps();
    }

    public static CamearaProps getPropsCamera() {
        CamearaProps res = new CamearaProps();
        res.current = PreferencesHelper.getCameraIdx();
        res.values.add("back");
        if (Camera.getNumberOfCameras() > 1) res.values.add("front");
        return res;
    }

    public static CamearaProps getPropsCameraAngle() {
        CamearaProps res = new CamearaProps();
        res.current = PreferencesHelper.getCameraAngleIdx();
        res.values.add("0");
        res.values.add("90");
        res.values.add("180");
        res.values.add("270");
        return res;
    }

    public static int getAngle(int idx) {
        if (idx == 1) return 90;
        if (idx == 2) return 180;
        if (idx == 3) return 270;
        return 0;
    }

    /**
     * While detection is stopped the camera is released, so its parameters cannot
     * be read. The last list that was read successfully is kept, otherwise
     * "get size" can only answer "camera is released" - which is useless when the
     * user wants to choose a resolution.
     */
    private static final List<String> cachedSizes = new ArrayList<>();
    private static int cachedCurrent = 0;

    /**
     * Reads the supported sizes by opening the camera for a moment. Used when
     * detection is stopped and nothing has been read yet: the parameters are
     * static, so a short open answers the question without starting detection.
     */
    public static CamearaProps readSizesNow(int cameraIndex) {
        Camera camera = null;
        try {
            camera = Camera.open(Math.max(0, cameraIndex));
            if (camera == null) return new CamearaProps();
            return getPropsCameraSize(camera.getParameters());
        } catch (Exception e) {
            return new CamearaProps();
        } finally {
            if (camera != null) {
                try { camera.release(); } catch (Exception ignored) { }
            }
        }
    }

    /** Marks the chosen size in the cache, so replies and the UI agree before the camera restarts. */
    public static void setCachedCurrent(int index) {
        synchronized (cachedSizes) {
            cachedCurrent = Math.max(0, index);
        }
    }

    public static CamearaProps getCachedCameraSize() {
        CamearaProps res = new CamearaProps();
        synchronized (cachedSizes) {
            res.values.addAll(cachedSizes);
            res.current = cachedCurrent;
        }
        return res;
    }

    public static CamearaProps getPropsCameraSize(Camera.Parameters p) {
        CamearaProps res = new CamearaProps();
        if (p == null) return res;

        Camera.Size cur = null;
        try { cur = p.getPreviewSize(); } catch (Exception ignored) { }

        List<Camera.Size> sizes = null;
        try { sizes = p.getSupportedPreviewSizes(); } catch (Exception ignored) { }
        if (sizes == null || sizes.isEmpty()) return res;

        for (int i = 0; i < sizes.size(); i++) {
            res.values.add(String.format("%s x %s", sizes.get(i).width, sizes.get(i).height));
            if (cur != null && cur.width == sizes.get(i).width && cur.height == sizes.get(i).height)
                res.current = i;
        }
        return res;
    }
}

