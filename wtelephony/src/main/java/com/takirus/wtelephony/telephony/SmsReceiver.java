package com.takirus.wtelephony.telephony;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.provider.Telephony;
import android.telephony.SmsMessage;

import com.takirus.common.commands.CommandBus;
import com.takirus.common.messages.MessageBus;
import com.takirus.common.proxy.ProxySettings;
import com.takirus.framework.common.Log;
import com.takirus.framework.common.MessageFactory;
import com.takirus.framework.interfaces.ILogger;
import com.takirus.wtelephony.telephony.preferences.PreferencesHelper;

/**
 * Incoming SMS handling, ported from the previous telephony module:
 *
 *   * a message from the configured number is treated as a command and is
 *     answered by SMS, so the detector can be driven without any data channel;
 *   * a message from anyone else is forwarded to the chat as "SMS <number>: ...";
 *   * a message that contains a proxy link switches the proxy on with the
 *     parameters from that link, which is how the old build was configured on a
 *     locked-down network.
 */
public class SmsReceiver extends BroadcastReceiver {

    private static final ILogger logger = Log.Instance();

    private final Context context;

    public SmsReceiver(Context c) {
        context = c;
    }

    @Override
    public void onReceive(Context ctx, Intent intent) {
        if (intent == null) return;

        try {
            SmsMessage[] messages = Telephony.Sms.Intents.getMessagesFromIntent(intent);
            if (messages == null || messages.length == 0) return;

            String from = messages[0].getDisplayOriginatingAddress();

            StringBuilder body = new StringBuilder();
            for (SmsMessage message : messages) {
                if (message != null) body.append(message.getMessageBody());
            }

            String text = body.toString().trim();
            if (text.isEmpty()) return;

            // A proxy link configures and enables the proxy; this is the SMS setup
            // path the previous generation had.
            if (ProxySettings.applyLink(text)) {
                logger.info("tph: proxy configured from SMS");
                publish("proxy enabled from SMS: " + ProxySettings.describe());
                return;
            }

            if (PreferencesHelper.isOwnNumber(from)) {
                boolean handled = CommandBus.dispatch(text, smsResponder(from));
                if (!handled) {
                    SmsSender.sendText(context, from, "unknown command. try: get proxy, set proxy on|off, info");
                }
                return;
            }

            if (PreferencesHelper.getForwardSms()) {
                publish("SMS " + from + ": " + text);
            }
        } catch (Throwable e) {
            logger.error(e);
        }
    }

    /** Answers commands by SMS, back to the sender. */
    private CommandBus.Responder smsResponder(final String from) {
        return new CommandBus.Responder() {
            @Override
            public void sendText(String text) {
                if (!PreferencesHelper.getSendText()) return;
                SmsSender.sendText(context, from, text);
            }

            @Override
            public void sendPhoto(byte[] jpg, String caption) {
                // Photos cannot be answered over SMS; the command still runs.
            }

            @Override
            public void sendFile(String path, String caption) {
                // Files cannot be answered over SMS either.
            }
        };
    }

    private void publish(String text) {
        MessageBus.publish(MessageFactory.GetMessageSendText(text));
    }
}
