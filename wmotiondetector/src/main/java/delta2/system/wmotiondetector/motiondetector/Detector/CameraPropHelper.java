package delta2.system.wmotiondetector.motiondetector.Detector;

import android.hardware.Camera;

import java.util.List;

import delta2.system.wmotiondetector.motiondetector.Preferences.PreferencesHelper;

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

