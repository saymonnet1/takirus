package com.takirus.whardwareinfo.hardwareinfo.commands;

import android.content.Context;

import com.takirus.common.Helper;
import com.takirus.common.commands.CommandBus;
import com.takirus.whardwareinfo.Module;
import com.takirus.whardwareinfo.R;
import com.takirus.whardwareinfo.hardwareinfo.hardware.BatteryLevelReceiver;
import com.takirus.whardwareinfo.hardwareinfo.hardware.CpuStat;
import com.takirus.whardwareinfo.hardwareinfo.hardware.DeviceUsage;
import com.takirus.whardwareinfo.hardwareinfo.hardware.WifiReceiver;
import com.takirus.whardwareinfo.hardwareinfo.preferences.PreferencesHelper;

/**
 * Remote commands of the hardware module, with the same texts the previous
 * generation used:
 *
 *   info                          (answered by every module, in order)
 *   set notify power on|off
 *   set notify connection on|off
 */
public class HardwareCommands implements CommandBus.Handler {

    /** Kept only so an old "whi info" does not become an unknown command. */
    private static final String LEGACY_PREFIX = "whi ";

    private final Context context;

    public HardwareCommands(Context c) {
        context = c;
    }

    @Override
    public boolean onCommand(String raw, CommandBus.Responder responder) {
        if (raw == null) return false;

        String command = raw.trim();
        if (command.startsWith("/")) command = command.substring(1).trim();
        // Commands arrive typed by hand: WHI Info and "whi   info" must work too.
        command = command.replaceAll("\\s+", " ").toLowerCase(java.util.Locale.US);
        if (command.isEmpty()) return false;

        // Commands are global now: "info" is answered by every module that has it.
        if (command.startsWith(LEGACY_PREFIX)) command = command.substring(LEGACY_PREFIX.length()).trim();
        if (command.isEmpty()) return false;

        if ("info".equals(command)) {
            reply(responder, info());
            return true;
        }

        if (command.startsWith("set notify power ")) {
            Boolean on = parseOnOff(command.substring("set notify power ".length()));
            if (on == null) return replyUsage(responder, "/set notify power on|off");
            PreferencesHelper.setNotifyPower(on);
            reply(responder, "notify power = " + (on ? "on" : "off"));
            return true;
        }

        if (command.startsWith("set notify connection ")) {
            Boolean on = parseOnOff(command.substring("set notify connection ".length()));
            if (on == null) return replyUsage(responder, "/set notify connection on|off");
            PreferencesHelper.setNotifyConnection(on);
            reply(responder, "notify connection = " + (on ? "on" : "off"));
            return true;
        }

        return false;
    }

    private String info() {
        StringBuilder sb = new StringBuilder(
                Helper.GetMessageHeader(context.getString(R.string.whi_module_name), Module._MODULE_CODE));
        try {
            // Processor load, memory and storage: what the phone is doing right now.
            sb.append("\n\n").append(DeviceUsage.all(context));
        } catch (Exception ignored) { }
        sb.append("\n\n").append(BatteryLevelReceiver.getBatInfo());
        sb.append("\n\n").append(WifiReceiver.getConInfo());
        sb.append("\n\n").append(libraries());

        String text = sb.toString();
        try {
            // The reply is also written to the journal: it is the only way to see
            // what the phone reported without opening the chat.
            com.takirus.common.FileLog.append("motion.log",
                    new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS",
                            java.util.Locale.US).format(new java.util.Date())
                            + " whi info [thread=" + Thread.currentThread().getName() + "]: "
                            + text.replace("\n", " | ") + "\n");
        } catch (Exception ignored) { }
        return text;
    }

    /** Runtime libraries, starting with TDLib: useful when a report is filed. */
    private static String libraries() {
        return "Библиотеки\n"
                + "  TDLib 1.8.69\n"
                + "  OpenSSL 3 (статически)\n"
                + "  logback-android 2.0.0\n"
                + "  slf4j 1.7.36\n"
                + "  AndroidX appcompat 1.6.1\n"
                + "  constraintlayout 2.1.4\n"
                + "  multidex 2.0.1\n"
                + "  AGP 8.1.4, Gradle 8.4 (сборка)";
    }

    private boolean replyUsage(CommandBus.Responder responder, String usage) {
        reply(responder, "usage: " + usage);
        return true;
    }

    private void reply(CommandBus.Responder responder, String text) {
        if (responder != null) responder.sendText(text);
    }

    private static Boolean parseOnOff(String value) {
        if (value == null) return null;
        String v = value.trim();
        if ("on".equalsIgnoreCase(v) || "true".equalsIgnoreCase(v) || "1".equals(v)) return Boolean.TRUE;
        if ("off".equalsIgnoreCase(v) || "false".equalsIgnoreCase(v) || "0".equals(v)) return Boolean.FALSE;
        return null;
    }
}
