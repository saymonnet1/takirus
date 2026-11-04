package com.takirus.wtelephony.telephony;

import android.content.Context;
import android.telephony.SmsManager;

import java.util.ArrayList;

import com.takirus.framework.common.Log;
import com.takirus.framework.interfaces.ILogger;

/** Sends SMS back to whoever sent a command by SMS. */
public final class SmsSender {

    private static final ILogger logger = Log.Instance();

    private SmsSender() { }

    public static void sendText(Context context, String phone, String text) {
        if (context == null || phone == null || phone.trim().isEmpty() || text == null) return;

        try {
            SmsManager sms = SmsManager.getDefault();
            ArrayList<String> parts = sms.divideMessage(text);
            sms.sendMultipartTextMessage(phone, null, parts, null, null);
        } catch (Exception e) {
            logger.error(e);
        }
    }
}
