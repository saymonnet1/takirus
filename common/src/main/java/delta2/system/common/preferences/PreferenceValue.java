package delta2.system.common.preferences;

import android.content.SharedPreferences;

public class PreferenceValue {
    String m_valueName;
    SharedPreferences m_settings;

    String m_defaultValueStr;
    int m_defaultValueNumInt;
    long m_defaultValueNumLong;
    float m_defaultValueNumFloat;
    boolean m_defaultValueBool;

    String m_currentValueStr;
    int m_currentValueNumInt;
    long m_currentValueNumLong;
    float m_currentValueNumFloat;
    boolean m_currentValueBool;

    boolean m_isNoActivate = true;

    public PreferenceValue(SharedPreferences settings, String valueName, String defaultValue) {
        m_settings = settings; m_valueName = valueName; m_defaultValueStr = defaultValue;
    }
    public PreferenceValue(SharedPreferences settings, String valueName, int defaultValue) {
        m_settings = settings; m_valueName = valueName; m_defaultValueNumInt = defaultValue;
    }
    public PreferenceValue(SharedPreferences settings, String valueName, long defaultValue) {
        m_settings = settings; m_valueName = valueName; m_defaultValueNumLong = defaultValue;
    }
    public PreferenceValue(SharedPreferences settings, String valueName, float defaultValue) {
        m_settings = settings; m_valueName = valueName; m_defaultValueNumFloat = defaultValue;
    }
    public PreferenceValue(SharedPreferences settings, String valueName, boolean defaultValue) {
        m_settings = settings; m_valueName = valueName; m_defaultValueBool = defaultValue;
    }

    public String getStr() {
        if (m_isNoActivate) {
            try { m_currentValueStr = m_settings.getString(m_valueName, m_defaultValueStr); }
            catch (Exception e) { m_currentValueStr = m_defaultValueStr; }
            m_isNoActivate = false;
        }
        return m_currentValueStr;
    }
    public void setStr(String val) {
        if (m_isNoActivate) getStr();
        if (!val.equals(m_currentValueStr)) {
            m_settings.edit().putString(m_valueName, val).apply();
            m_currentValueStr = val;
        }
    }

    public int getInt() {
        if (m_isNoActivate) {
            try { m_currentValueNumInt = m_settings.getInt(m_valueName, m_defaultValueNumInt); }
            catch (Exception e) { m_currentValueNumInt = m_defaultValueNumInt; }
            m_isNoActivate = false;
        }
        return m_currentValueNumInt;
    }
    public void setInt(int val) {
        if (m_isNoActivate) getInt();
        if (m_currentValueNumInt != val) {
            m_settings.edit().putInt(m_valueName, val).apply();
            m_currentValueNumInt = val;
        }
    }

    public long getLong() {
        if (m_isNoActivate) {
            try { m_currentValueNumLong = m_settings.getLong(m_valueName, m_defaultValueNumLong); }
            catch (Exception e) { m_currentValueNumLong = m_defaultValueNumLong; }
            m_isNoActivate = false;
        }
        return m_currentValueNumLong;
    }
    public void setLong(long val) {
        if (m_isNoActivate) getLong();
        if (m_currentValueNumLong != val) {
            m_settings.edit().putLong(m_valueName, val).apply();
            m_currentValueNumLong = val;
        }
    }

    public boolean getBool() {
        if (m_isNoActivate) {
            try { m_currentValueBool = m_settings.getBoolean(m_valueName, m_defaultValueBool); }
            catch (Exception e) { m_currentValueBool = m_defaultValueBool; }
            m_isNoActivate = false;
        }
        return m_currentValueBool;
    }
    public void setBool(boolean val) {
        if (m_isNoActivate) getBool();
        if (m_currentValueBool != val) {
            m_settings.edit().putBoolean(m_valueName, val).apply();
            m_currentValueBool = val;
        }
    }

    public float getFloat() {
        if (m_isNoActivate) {
            try { m_currentValueNumFloat = m_settings.getFloat(m_valueName, m_defaultValueNumFloat); }
            catch (Exception e) { m_currentValueNumFloat = m_defaultValueNumFloat; }
            m_isNoActivate = false;
        }
        return m_currentValueNumFloat;
    }
    public void setFloat(float val) {
        if (m_currentValueNumFloat != val) {
            m_settings.edit().putFloat(m_valueName, val).apply();
            m_currentValueNumFloat = val;
        }
    }
}

