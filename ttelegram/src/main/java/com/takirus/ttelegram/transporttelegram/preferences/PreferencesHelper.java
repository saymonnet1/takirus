package com.takirus.ttelegram.transporttelegram.preferences;

import android.content.Context;
import android.content.SharedPreferences;

import com.takirus.common.preferences.PreferenceValue;
import com.takirus.common.proxy.ProxySettings;
import com.takirus.common.preferences.PreferencesHelperBase;


public class PreferencesHelper extends PreferencesHelperBase {

    public static final String APP_PREFERENCES = "ttelegram.preference";

    public static final String PHONE_NUM = "PHONE_NUM";
    public static final String SESSION_REVOKED = "SESSION_REVOKED";
    public static final String TG_USER_ID = "TG_USER_ID";
    public static final String FLOOD_UNTIL = "FLOOD_UNTIL";
    public static final String BOT_MODE = "BOT_MODE";
    public static final String BOT_TOKEN = "BOT_TOKEN";
    public static final String CHAT_ID = "CHAT_ID";
    public static final String PAIRING_CODE = "PAIRING_CODE";
    public static final String MY_ID = "MY_ID";
    public static final String NOTIFY_ONLINE = "NOTIFY_ONLINE";
    public static final String EMAIL = "EMAIL";

    public static final String PROXY_ENABLED = "PROXY_ENABLED";
    public static final String PROXY_HOST = "PROXY_HOST";
    public static final String PROXY_PORT = "PROXY_PORT";
    public static final String PROXY_SECRET = "PROXY_SECRET";
    public static final String PROXY_TYPE = "PROXY_TYPE";
    public static final String PROXY_USER = "PROXY_USER";
    public static final String PROXY_PASS = "PROXY_PASS";

    public static final String SEND_TEXT = "SEND_TEXT";
    public static final String SEND_FILE = "SEND_FILE";
    public static final String SEND_PHOTO = "SEND_PHOTO";
    public static final String SEND_LOCATION = "SEND_LOCATION";

    private static SharedPreferences mSettings;

    private static PreferenceValue _phoneNum;
    private static PreferenceValue _sessionRevoked;
    private static PreferenceValue _tgUserId;
    private static PreferenceValue _floodUntil;
    private static PreferenceValue _botMode;
    private static PreferenceValue _botToken;
    private static PreferenceValue _chatId;
    private static PreferenceValue _pairingCode;
    private static PreferenceValue _myId;
    private static PreferenceValue _notifyOnline;
    private static PreferenceValue _email;
    private static PreferenceValue _proxyEnabled;
    private static PreferenceValue _proxyHost;
    private static PreferenceValue _proxyPort;
    private static PreferenceValue _proxySecret;
    private static PreferenceValue _proxyType;
    private static PreferenceValue _proxyUser;
    private static PreferenceValue _proxyPass;

    private static PreferenceValue _sendText;
    private static PreferenceValue _sendFile;
    private static PreferenceValue _sendPhoto;
    private static PreferenceValue _sendLocation;

    public static void Init(Context context){
        mSettings = context.getSharedPreferences(PreferencesHelper.APP_PREFERENCES, Context.MODE_PRIVATE);

        _phoneNum = new PreferenceValue(mSettings, PHONE_NUM, "");
        _sessionRevoked = new PreferenceValue(mSettings, SESSION_REVOKED, false);
        _tgUserId = new PreferenceValue(mSettings, TG_USER_ID, 0L);
        _floodUntil = new PreferenceValue(mSettings, FLOOD_UNTIL, 0L);
        _botMode = new PreferenceValue(mSettings, BOT_MODE, false);
        _botToken = new PreferenceValue(mSettings, BOT_TOKEN, "");
        _chatId = new PreferenceValue(mSettings, CHAT_ID, 0L);
        _pairingCode = new PreferenceValue(mSettings, PAIRING_CODE, 0);
        _myId = new PreferenceValue(mSettings, MY_ID, -1);
        _notifyOnline = new PreferenceValue(mSettings, NOTIFY_ONLINE, true);
        _email = new PreferenceValue(mSettings, EMAIL, "");
        _proxyEnabled = new PreferenceValue(mSettings, PROXY_ENABLED, false);
        _proxyHost = new PreferenceValue(mSettings, PROXY_HOST, "");
        _proxyPort = new PreferenceValue(mSettings, PROXY_PORT, 443);
        _proxySecret = new PreferenceValue(mSettings, PROXY_SECRET, "");
        _proxyType = new PreferenceValue(mSettings, PROXY_TYPE, "mtproto");
        _proxyUser = new PreferenceValue(mSettings, PROXY_USER, "");
        _proxyPass = new PreferenceValue(mSettings, PROXY_PASS, "");

        _sendText = new PreferenceValue(mSettings, SEND_TEXT, true);
        _sendFile = new PreferenceValue(mSettings, SEND_FILE, true);
        _sendPhoto = new PreferenceValue(mSettings, SEND_PHOTO, true);
        _sendLocation = new PreferenceValue(mSettings, SEND_LOCATION, true);
    }

    private static void ensure(){
        if (mSettings == null && context != null) Init(context);
    }

    //region NOTIFY_ONLINE
    public static void SetNotifyOnline(boolean val) { ensure(); _notifyOnline.setBool(val); }
    public static boolean GetNotifyOnline() { ensure(); return _notifyOnline.getBool(); }
    //endregion

    //region BOT_MODE
    /** true: authorise with a @BotFather token instead of a user account. */
    public static void setBotMode(boolean val) { ensure(); _botMode.setBool(val); }
    public static boolean getBotMode() { ensure(); return _botMode.getBool(); }

    public static void setBotToken(String val) { ensure(); _botToken.setStr(val == null ? "" : val); }
    public static String getBotToken() { ensure(); return _botToken.getStr(); }
    //endregion

    //region FLOOD_UNTIL
    public static void setFloodUntil(long val) { ensure(); _floodUntil.setLong(val); }
    public static long getFloodUntil() { ensure(); return _floodUntil.getLong(); }
    //endregion

    //region TG_USER_ID
    public static void setTelegramUserId(long val) { ensure(); _tgUserId.setLong(val); }
    public static long getTelegramUserId() { ensure(); return _tgUserId.getLong(); }
    //endregion

    //region SESSION_REVOKED
    public static void setSessionRevoked(boolean val) { ensure(); _sessionRevoked.setBool(val); }
    public static boolean isSessionRevoked() { ensure(); return _sessionRevoked.getBool(); }
    //endregion

    //region PHONE_NUM
    public static void SetPhoneNum(String val) { ensure(); _phoneNum.setStr(val); }
    public static String getPhoneNum() { ensure(); return _phoneNum.getStr(); }
    //endregion

    //region EMAIL
    public static void SetEmail(String val) { ensure(); _email.setStr(val); }
    public static String getEmail() { ensure(); return _email.getStr(); }
    //endregion

    //region PROXY
    public static void setProxyEnabled(boolean val) { ProxySettings.setEnabled(val); }
    public static boolean getProxyEnabled() { return ProxySettings.isEnabled(); }

    public static void setProxyHost(String val) { ProxySettings.setHost(val); }
    public static String getProxyHost() { return ProxySettings.getHost(); }

    public static void setProxyPort(int val) { ProxySettings.setPort(val); }
    public static int getProxyPort() { return ProxySettings.getPort(); }

    public static void setProxySecret(String val) { ProxySettings.setSecret(val); }
    public static String getProxySecret() { return ProxySettings.getSecret(); }

    /** "mtproto" or "socks5". */
    public static void setProxyType(String val) { ProxySettings.setType(val); }
    public static String getProxyType() { return ProxySettings.getType(); }

    public static void setProxyUser(String val) { ProxySettings.setUser(val); }
    public static String getProxyUser() { return ProxySettings.getUser(); }

    public static void setProxyPass(String val) { ProxySettings.setPass(val); }
    public static String getProxyPass() { return ProxySettings.getPass(); }
    //endregion

    //region CODE / PASSWORD / EMAIL CODE (transient, never persisted)
    public static String code = "";
    public static String pass = "";
    public static String emailCode = "";
    //endregion

    //region PAIRING_CODE
    public static void setPairingCode(int val) { ensure(); _pairingCode.setInt(val); }
    public static int getPairingCode() { ensure(); return _pairingCode.getInt(); }
    //endregion

    //region CHAT_ID
    public static void SetChatId(long val) { ensure(); _chatId.setLong(val); }
    public static long getChatId() { ensure(); return _chatId.getLong(); }
    public static boolean existsChatId(){ return getChatId() > 0; }
    //endregion

    //region MY_ID
    public static void SetMyId(int val) { ensure(); _myId.setInt(val); }
    public static int getMyId() { ensure(); return _myId.getInt(); }
    //endregion

    //region SEND_*
    public static void setSendText(boolean val) { ensure(); _sendText.setBool(val); }
    public static boolean getSendText() { ensure(); return _sendText.getBool(); }

    public static void setSendFile(boolean val) { ensure(); _sendFile.setBool(val); }
    public static boolean getSendFile() { ensure(); return _sendFile.getBool(); }

    public static void setSendPhoto(boolean val) { ensure(); _sendPhoto.setBool(val); }
    public static boolean getSendPhoto() { ensure(); return _sendPhoto.getBool(); }

    public static void setSendLocation(boolean val) { ensure(); _sendLocation.setBool(val); }
    public static boolean getSendLocation() { ensure(); return _sendLocation.getBool(); }
    //endregion
}
