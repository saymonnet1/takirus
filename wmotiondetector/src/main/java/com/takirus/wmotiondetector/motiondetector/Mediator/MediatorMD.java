package com.takirus.wmotiondetector.motiondetector.Mediator;

import java.util.ArrayList;
import java.util.List;

import com.takirus.wmotiondetector.motiondetector.Common.RawPicture;
import com.takirus.wmotiondetector.motiondetector.Detector.CamearaProps;
import com.takirus.wmotiondetector.motiondetector.Detector.MDManager;

/**
 * Internal mediator only — transport methods (sendText/sendPhoto/callVoice)
 * have been intentionally removed, because this build has no outbound
 * transport. Photos are saved to disk by the detector itself.
 */
public class MediatorMD {

    // region IGetRawPciture
    private static IGetRawPciture _IGetRawPciture;

    public static void registerGetRawPciture(IGetRawPciture p) { _IGetRawPciture = p; }

    public static void GetRawPciture(RawPicture p, boolean isSmallPict) {
        if (_IGetRawPciture != null) _IGetRawPciture.GetRawPicture(p, isSmallPict);
    }

    private static MDManager _manager;

    public static void setManager(MDManager m) { _manager = m; }

    /** One frame without switching detection on; the camera is released afterwards. */
    public static void CaptureOnce(RawPicture picture) {
        MDManager m = _manager;
        if (m != null) m.captureOnce(picture);
    }

    public static void onDestroy() { _manager = null; }
    // endregion

    // region ICommandExcecuted
    private static final List<ICommandExcecuted> _CommandExcecuted = new ArrayList<>();

    public static void registerCommandExcecuted(ICommandExcecuted t) { _CommandExcecuted.add(t); }
    public static void unregisterCommandExcecuted(ICommandExcecuted t) { _CommandExcecuted.remove(t); }

    public static void OnCommandExcecuted(String cmd) {
        for (ICommandExcecuted c : _CommandExcecuted) c.OnCommandExcecuted(cmd);
    }
    // endregion

    // region IGetCameraProp
    private static IGetCameraProp _GetCameraProp;

    public static void setCameraProp(IGetCameraProp p) { _GetCameraProp = p; }

    public static void SendCameraProp(String msgId, String p) {
        if (_GetCameraProp != null) _GetCameraProp.SendCameraProp(msgId, p);
    }

    public static CamearaProps GetCameraProps(String prop) {
        return _GetCameraProp != null ? _GetCameraProp.GetCameraProps(prop) : null;
    }
    // endregion

    // region ICameraStarted
    private static ICameraStarted _CameraStarted;

    public static void setOnCameraStarted(ICameraStarted p) { _CameraStarted = p; }

    public static void OnCameraStartted(boolean isStarted) {
        if (_CameraStarted != null) _CameraStarted.OnCameraStartted(isStarted);
    }
    // endregion

    private static String _info = "";
    public static void SetInfo(String i) { _info = i; }
    public static String GetInfo() { return _info; }

    /**
     * Whether the detector module is actually running. Owned by the app-level
     * ModuleManager, read by the settings screen so that the on/off control has
     * a single source of truth.
     */
    private static volatile boolean _active = false;
    public static void SetActive(boolean active) { _active = active; }
    public static boolean IsActive() { return _active; }

    private static IGetWorkingTime _GetWorkingTime;
    public static void setGetWorkingTime(IGetWorkingTime m) { _GetWorkingTime = m; }
    public static long GetWorkingTime() {
        return _GetWorkingTime != null ? _GetWorkingTime.getWorkingTime() : 0;
    }
}

