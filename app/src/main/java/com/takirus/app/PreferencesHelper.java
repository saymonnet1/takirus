package com.takirus.app;

import android.content.Context;
import android.content.SharedPreferences;

import com.takirus.common.preferences.PreferenceValue;
import com.takirus.common.preferences.PreferencesHelperBase;


public class PreferencesHelper extends PreferencesHelperBase {

    public static final String APP_PREFERENCES = "preference.main";
    public static final String AUTO_START = "AUTO_START";
    public static final String LOG_LEVEL = "LOG_LEVEL";

    private static SharedPreferences mSettings;
    private static PreferenceValue _autoStart;
    private static PreferenceValue _LogLevel;

    public static void init() {
        if (mSettings != null) return;
        mSettings = context.getSharedPreferences(APP_PREFERENCES, Context.MODE_PRIVATE);
        _autoStart = new PreferenceValue(mSettings, AUTO_START, true);
        _LogLevel = new PreferenceValue(mSettings, LOG_LEVEL, "WARN");
    }

    private static void ensureInit() {
        if (mSettings == null) init();
    }

    //region START NOTICE

    /** When the chat was last told that the app is running. */
    public static final String START_NOTICE_AT = "START_NOTICE_AT";
    /** Set before an explicit /restart, so the new process always announces itself. */
    public static final String START_NOTICE_FORCE = "START_NOTICE_FORCE";

    /** Optional wake-up alarm that keeps chat commands responsive in Doze. */
    public static final String FAST_RESPONSE = "FAST_RESPONSE";
    /** When the overheating warning was last sent to the chat. */
    public static final String OVERHEAT_WARN_AT = "OVERHEAT_WARN_AT";

    public static boolean isFastResponseEnabled() {
        ensureInit();
        return mSettings.getBoolean(FAST_RESPONSE, false);
    }

    public static void setFastResponseEnabled(boolean value) {
        ensureInit();
        mSettings.edit().putBoolean(FAST_RESPONSE, value).apply();
    }

    public static long getOverheatWarnAt() {
        ensureInit();
        return mSettings.getLong(OVERHEAT_WARN_AT, 0L);
    }

    public static void setOverheatWarnAt(long value) {
        ensureInit();
        mSettings.edit().putLong(OVERHEAT_WARN_AT, value).apply();
    }

    /** Whether the chat is told that the app has started. */
    public static final String START_NOTICE_ENABLED = "START_NOTICE_ENABLED";

    public static boolean isStartNoticeEnabled() {
        ensureInit();
        return mSettings.getBoolean(START_NOTICE_ENABLED, true);
    }

    public static void setStartNoticeEnabled(boolean value) {
        ensureInit();
        mSettings.edit().putBoolean(START_NOTICE_ENABLED, value).apply();
    }

    public static long getStartNoticeAt() {
        ensureInit();
        return mSettings.getLong(START_NOTICE_AT, 0L);
    }

    public static void setStartNoticeAt(long value) {
        ensureInit();
        mSettings.edit().putLong(START_NOTICE_AT, value).apply();
    }

    public static boolean isStartNoticeForced() {
        ensureInit();
        return mSettings.getBoolean(START_NOTICE_FORCE, false);
    }

    public static void setStartNoticeForced(boolean value) {
        ensureInit();
        mSettings.edit().putBoolean(START_NOTICE_FORCE, value).apply();
    }

    //endregion START NOTICE

    //region AUTO_START
    public static void setAutoStart(boolean val) {
        ensureInit();
        _autoStart.setBool(val);
    }

    public static boolean isBatteryOptAsked() {
        ensureInit();
        return new PreferenceValue(mSettings, "BATTERY_OPT_ASKED", false).getBool();
    }

    public static void setBatteryOptAsked() {
        ensureInit();
        new PreferenceValue(mSettings, "BATTERY_OPT_ASKED", false).setBool(true);
    }

    public static boolean isVendorAutostartAsked() {
        ensureInit();
        return new PreferenceValue(mSettings, "VENDOR_AUTOSTART_ASKED", false).getBool();
    }

    public static void setVendorAutostartAsked() {
        ensureInit();
        new PreferenceValue(mSettings, "VENDOR_AUTOSTART_ASKED", false).setBool(true);
    }

    public static boolean getAutoStart() {
        ensureInit();
        return _autoStart.getBool();
    }
    //endregion AUTO_START

    //region LOG_LEVEL
    public static void setLogLevel(String val) {
        ensureInit();
        _LogLevel.setStr(val);
    }

    public static String getLogLevel() {
        ensureInit();
        return _LogLevel.getStr();
    }
    //endregion LOG_LEVEL

    /**
     * One-time switch: modules used to default to enabled, so existing installs
     * keep their saved "on" value. This flag makes the new default apply once.
     */
    public static boolean isModuleDefaultsApplied() {
        ensureInit();
        return new PreferenceValue(mSettings, "MODULE_DEFAULTS_APPLIED_V2", false).getBool();
    }

    /**
     * The detector module is on out of the box: detection itself stays stopped,
     * but the module must answer commands so /start works from the chat.
     */
    public static boolean isDetectorDefaultApplied() {
        ensureInit();
        return new PreferenceValue(mSettings, "DETECTOR_DEFAULT_APPLIED", false).getBool();
    }

    public static void setDetectorDefaultApplied() {
        ensureInit();
        new PreferenceValue(mSettings, "DETECTOR_DEFAULT_APPLIED", false).setBool(true);
    }

    public static void setModuleDefaultsApplied() {
        ensureInit();
        new PreferenceValue(mSettings, "MODULE_DEFAULTS_APPLIED_V2", false).setBool(true);
    }

    /** The start screen is accepted once; changing the terms can reset this flag. */
    public static boolean isOnboardingAccepted() {
        ensureInit();
        return new PreferenceValue(mSettings, "ONBOARDING_ACCEPTED", false).getBool();
    }

    public static void setOnboardingAccepted(boolean accepted) {
        ensureInit();
        new PreferenceValue(mSettings, "ONBOARDING_ACCEPTED", false).setBool(accepted);
    }

    public static boolean getIsActiveModule(String moduleId) {
        ensureInit();
        PreferenceValue p = new PreferenceValue(mSettings, moduleId, false);
        return p.getBool();
    }

    public static void setIsActiveModule(String moduleId, boolean isActive) {
        ensureInit();
        PreferenceValue p = new PreferenceValue(mSettings, moduleId, false);
        p.setBool(isActive);
    }
}

