package com.takirus.wtelephony.telephony.commands;

import android.content.Context;

import java.util.Locale;

import com.takirus.common.commands.CommandBus;
import com.takirus.common.proxy.ProxySettings;
import com.takirus.wtelephony.R;
import com.takirus.wtelephony.Module;
import com.takirus.wtelephony.telephony.preferences.PreferencesHelper;

/**
 * Commands of the telephony module.
 *
 *   get proxy          — proxy state (on/off, type, address)
 *   set proxy on|off   — switches the proxy, the transport is notified at once
 *   info               — phone number, SMS forwarding and proxy state
 *
 * A proxy link received by SMS configures the proxy automatically, see
 * SmsReceiver.
 */
public class TelephonyCommands implements CommandBus.Handler {

    private final Context context;

    public TelephonyCommands(Context c) {
        context = c;
    }

    @Override
    public boolean onCommand(String raw, CommandBus.Responder responder) {
        if (raw == null) return false;

        String command = normalize(raw);
        if (command.isEmpty()) return false;

        if ("proxy".equals(command)) {
            command = "get proxy";
        }
        if ("get proxy".equals(command)) {
            reply(responder, "proxy = " + ProxySettings.describe());
            return true;
        }

        if (command.startsWith("set proxy ")) {
            String value = command.substring("set proxy ".length()).trim();
            if ("on".equals(value)) {
                ProxySettings.setEnabled(true);
                reply(responder, ProxySettings.isConfigured()
                        ? "proxy = " + ProxySettings.describe()
                        : "proxy enabled, but no server is configured yet. send a proxy link by SMS");
                return true;
            }
            if ("off".equals(value)) {
                ProxySettings.setEnabled(false);
                reply(responder, "proxy = " + ProxySettings.describe());
                return true;
            }
            reply(responder, "usage: /set proxy on|off");
            return true;
        }

        if ("info".equals(command)) {
            reply(responder, info());
            return true;
        }

        return false;
    }

    private String info() {
        StringBuilder sb = new StringBuilder();
        sb.append(context.getString(R.string.tph_module_name)).append(" [").append(Module._MODULE_CODE).append("]");
        sb.append("\n\nphone = ").append(PreferencesHelper.getPhoneNum().isEmpty()
                ? "not set" : PreferencesHelper.getPhoneNum());
        sb.append("\nforward sms = ").append(PreferencesHelper.getForwardSms() ? "on" : "off");
        sb.append("\nproxy = ").append(ProxySettings.describe());
        return sb.toString();
    }

    private void reply(CommandBus.Responder responder, String text) {
        if (responder != null) responder.sendText(text);
    }

    private static String normalize(String raw) {
        String command = raw.trim();
        if (command.startsWith("/")) command = command.substring(1).trim();
        command = command.replaceAll("\\s+", " ");
        return command.toLowerCase(Locale.US);
    }
}
