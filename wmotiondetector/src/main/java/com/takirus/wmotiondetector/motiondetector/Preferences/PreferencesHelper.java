package com.takirus.wmotiondetector.motiondetector.Preferences;

import android.content.Context;
import android.content.SharedPreferences;

import com.takirus.common.preferences.PreferenceValue;
import com.takirus.common.preferences.PreferencesHelperBase;

public class PreferencesHelper extends PreferencesHelperBase {

    public static final String APP_PREFERENCES = "wmotiondetector.preference";

    public static final String DELTA = "DELTA";
    public static final String DEVICE_NAME = "DEVICE_NAME";
    public static final String IS_ACTIVE = "IS_ACTIVE";
    public static final String VOICE_CALL = "VOICE_CALL";

    public static final String CAMERA_IDX = "CAMERA_IDX";
    public static final String CAMERA_SIZE_IDX = "CAMERA_SIZE_IDX";
    public static final String CAMERA_ANGLE_IDX = "CAMERA_ANGLE_IDX";

    public static final String FRAME_INTERVAL = "FRAME_INTERVAL";
    public static final String SAVE_PHOTO = "SAVE_PHOTO";
    public static final String MIN_SAVE_INTERVAL_SEC = "MIN_SAVE_INTERVAL_SEC";
    public static final String FLASH_ON = "FLASH_ON";

    private static SharedPreferences mSettings;

    private static PreferenceValue _isActive;
    private static PreferenceValue _isVoiceCall;
    private static PreferenceValue _delta;
    private static PreferenceValue _deviceName;

    private static PreferenceValue _cameraIdx;
    private static PreferenceValue _cameraSizeIdx;
    private static PreferenceValue _cameraAngleIdx;
    private static PreferenceValue _cameraAngleFront;
    private static PreferenceValue _cameraFix;
    private static PreferenceValue _autofocus;
    private static PreferenceValue _settle;
    private static PreferenceValue _settleFrames;

    private static PreferenceValue _frameInterval;
    private static PreferenceValue _savePhoto;
    private static PreferenceValue _minSaveIntervalSec;
    private static PreferenceValue _flashOn;

    private static boolean initialized = false;

    public static void init(Context c) {
        if (initialized) return;
        mSettings = c.getSharedPreferences(APP_PREFERENCES, Context.MODE_PRIVATE);

        _isActive = new PreferenceValue(mSettings, IS_ACTIVE, false);
        _isVoiceCall = new PreferenceValue(mSettings, VOICE_CALL, false);
        _delta = new PreferenceValue(mSettings, DELTA, 8);
        _deviceName = new PreferenceValue(mSettings, DEVICE_NAME, "");

        _cameraIdx = new PreferenceValue(mSettings, CAMERA_IDX, 0);
        _cameraSizeIdx = new PreferenceValue(mSettings, CAMERA_SIZE_IDX, 0);
        _cameraAngleIdx = new PreferenceValue(mSettings, CAMERA_ANGLE_IDX, 0);
        _cameraAngleFront = new PreferenceValue(mSettings, CAMERA_ANGLE_FRONT, 0);
        _cameraFix = new PreferenceValue(mSettings, CAMERA_FIX, false);
        _autofocus = new PreferenceValue(mSettings, AUTOFOCUS, false);
        _settle = new PreferenceValue(mSettings, SETTLE, false);
        _settleFrames = new PreferenceValue(mSettings, SETTLE_FRAMES, 2);

        _frameInterval = new PreferenceValue(mSettings, FRAME_INTERVAL, 400);
        _economy = new PreferenceValue(mSettings, ECONOMY, false);
        _savePhoto = new PreferenceValue(mSettings, SAVE_PHOTO, false);
        _minSaveIntervalSec = new PreferenceValue(mSettings, MIN_SAVE_INTERVAL_SEC, 2);
        _flashOn = new PreferenceValue(mSettings, FLASH_ON, false);
        com.takirus.wmotiondetector.motiondetector.Detector.GridMask.init(c);

        initialized = true;
    }

    private static void ensure() {
        if (!initialized && context != null) init(context);
    }

    //region IS_ACTIVE
    public static void SetIsActive(boolean v) { ensure(); _isActive.setBool(v); }
    public static boolean getFlashOn() { return _flashOn != null && _flashOn.getBool(); }

    public static void setFlashOn(boolean on) { if (_flashOn != null) _flashOn.setBool(on); }

    public static boolean GetIsActive() { ensure(); return _isActive.getBool(); }
    //endregion

    //region VOICE_CALL
    public static void setIsVoiceCall(boolean v) { ensure(); _isVoiceCall.setBool(v); }
    public static boolean getIsVoiceCall() { ensure(); return _isVoiceCall.getBool(); }
    //endregion

    //region DELTA
    public static void setDelta(int v) { ensure(); _delta.setInt(v); }
    public static int getDelta() { ensure(); return _delta.getInt(); }
    //endregion

    //region DEVICE_NAME
    public static void setDeviceName(String v) { ensure(); _deviceName.setStr(v); }
    public static String getDeviceName() { ensure(); return _deviceName.getStr(); }
    //endregion

    //region CAMERA_IDX
    public static void setCameraIdx(int v) { ensure(); _cameraIdx.setInt(v); }
    public static int getCameraIdx() { ensure(); return _cameraIdx.getInt(); }
    //endregion

    //region CAMERA_SIZE_IDX
    public static void setCameraSizeIdx(int v) { ensure(); _cameraSizeIdx.setInt(v); }
    public static int getCameraSizeIdx() { ensure(); return _cameraSizeIdx.getInt(); }
    //endregion

    //region CAMERA_ANGLE_IDX

    /** Rotation is stored per camera: the front and the back sensor often differ. */
    public static final String CAMERA_ANGLE_BACK = "CAMERA_ANGLE_BACK";
    public static final String CAMERA_ANGLE_FRONT = "CAMERA_ANGLE_FRONT";
    private static boolean angleMigrated;

    public static void setCameraAngleIdx(int v) {
        ensure();
        if (getCameraIdx() == 0) {
            new PreferenceValue(mSettings, CAMERA_ANGLE_BACK, 0).setInt(v);
        } else {
            _cameraAngleFront.setInt(v);
        }
    }

    public static int getCameraAngleIdx() {
        ensure();
        migrateAngles();
        if (getCameraIdx() == 0) {
            return new PreferenceValue(mSettings, CAMERA_ANGLE_BACK, 0).getInt();
        }
        return _cameraAngleFront.getInt();
    }

    /** Copies the old single value into both cameras once. */
    private static void migrateAngles() {
        if (angleMigrated) return;
        angleMigrated = true;
        if (mSettings.contains(CAMERA_ANGLE_BACK) || mSettings.contains(CAMERA_ANGLE_FRONT)) return;
        int old = mSettings.getInt(CAMERA_ANGLE_IDX, 0);
        mSettings.edit()
                .putInt(CAMERA_ANGLE_BACK, old)
                .putInt(CAMERA_ANGLE_FRONT, old)
                .apply();
    }

    //endregion

    //region CAMERA_FIX

    /** Forces neutral white balance, 50 Hz antibanding and no colour effect. */
    public static final String CAMERA_FIX = "CAMERA_FIX";

    public static void setCameraFix(boolean value) { ensure(); _cameraFix.setBool(value); }

    public static boolean getCameraFix() { ensure(); return _cameraFix.getBool(); }
    //endregion

    //region AUTOFOCUS / SETTLE

    /** Focus before a still photo instead of grabbing the next preview frame. */
    public static final String AUTOFOCUS = "AUTOFOCUS";
    /** Drop the first frames after the camera opens so AE/AWB can settle. */
    public static final String SETTLE = "SETTLE";
    public static final String SETTLE_FRAMES = "SETTLE_FRAMES";

    public static void setAutoFocus(boolean value) { ensure(); _autofocus.setBool(value); }
    public static boolean getAutoFocus() { ensure(); return _autofocus.getBool(); }

    public static void setSettle(boolean value) { ensure(); _settle.setBool(value); }
    public static boolean getSettle() { ensure(); return _settle.getBool(); }

    public static void setSettleFrames(int value) { ensure(); _settleFrames.setInt(Math.max(0, Math.min(10, value))); }
    public static int getSettleFrames() { ensure(); return _settleFrames.getInt(); }

    /** Frames to skip right after opening the camera, 0 when disabled. */
    public static int getEffectiveSettleFrames() {
        return getSettle() ? getSettleFrames() : 0;
    }
    //endregion

    //region FRAME_INTERVAL
    public static void setFrameInterval(int v) { ensure(); _frameInterval.setInt(v); }
    public static int getFrameInterval() { ensure(); return _frameInterval.getInt(); }

    /** Economy mode slows the analysis down; useful when the phone gets hot. */
    public static final String ECONOMY = "ECONOMY";
    private static PreferenceValue _economy;

    public static void setEconomy(boolean value) { ensure(); _economy.setBool(value); }

    public static boolean getEconomy() { ensure(); return _economy.getBool(); }

    /** Frame interval the detector should use right now. */
    public static int getEffectiveFrameInterval() {
        int frame = getFrameInterval();
        return getEconomy() ? Math.max(frame, 1000) : frame;
    }
    //endregion

    //region SAVE_PHOTO
    public static void setSavePhoto(boolean v) { ensure(); _savePhoto.setBool(v); }
    public static boolean getSavePhoto() { ensure(); return _savePhoto.getBool(); }
    //endregion

    //region MIN_SAVE_INTERVAL_SEC
    public static void setMinSaveIntervalSec(int v) { ensure(); _minSaveIntervalSec.setInt(v); }
    public static int getMinSaveIntervalSec() { ensure(); return _minSaveIntervalSec.getInt(); }
    //endregion
}

