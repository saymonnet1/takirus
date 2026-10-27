package delta2.system.wtelephony.telephony.preferences;

import android.content.Context;
import android.content.SharedPreferences;

import delta2.system.common.preferences.PreferenceValue;
import delta2.system.common.preferences.PreferencesHelperBase;

/**
 * Settings of the telephony module: the number commands are accepted from and
 * whether incoming SMS should be forwarded to the chat.
 */
public class PreferencesHelper extends PreferencesHelperBase {

    private static final String APP_PREFERENCES = "wtelephony.preference";

    private static final String PHONE_NUM = "PHONE_NUM";
    private static final String FORWARD_SMS = "FORWARD_SMS";
    private static final String SEND_TEXT = "SEND_TEXT";

    private static SharedPreferences settings;
    private static PreferenceValue phoneNum;
    private static PreferenceValue forwardSms;
    private static PreferenceValue sendText;

    public static void Init(Context context) {
        if (settings != null || context == null) return;
        settings = context.getSharedPreferences(APP_PREFERENCES, Context.MODE_PRIVATE);

        phoneNum = new PreferenceValue(settings, PHONE_NUM, "");
        forwardSms = new PreferenceValue(settings, FORWARD_SMS, true);
        sendText = new PreferenceValue(settings, SEND_TEXT, true);
    }

    private static void ensure() {
        if (settings == null && context != null) Init(context);
    }

    public static void setPhoneNum(String val) { ensure(); if (phoneNum != null) phoneNum.setStr(val); }
    public static String getPhoneNum() { ensure(); return phoneNum == null ? "" : phoneNum.getStr(); }

    public static void setForwardSms(boolean val) { ensure(); if (forwardSms != null) forwardSms.setBool(val); }
    public static boolean getForwardSms() { ensure(); return forwardSms == null || forwardSms.getBool(); }

    public static void setSendText(boolean val) { ensure(); if (sendText != null) sendText.setBool(val); }
    public static boolean getSendText() { ensure(); return sendText == null || sendText.getBool(); }

    /** Last six digits: enough to recognise the number in any format. */
    public static boolean isOwnNumber(String address) {
        String own = digitsOnly(getPhoneNum());
        String from = digitsOnly(address);
        if (own.isEmpty() || from.isEmpty()) return false;
        if (own.length() > 6) own = own.substring(own.length() - 6);
        if (from.length() > 6) from = from.substring(from.length() - 6);
        return own.equals(from);
    }

    private static String digitsOnly(String value) {
        if (value == null) return "";
        return value.replaceAll("[^0-9]", "");
    }
}
