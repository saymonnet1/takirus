package delta2.system.whardwareinfo.hardwareinfo.commands;

import android.content.Context;

import delta2.system.common.Helper;
import delta2.system.common.commands.CommandBus;
import delta2.system.whardwareinfo.Module;
import delta2.system.whardwareinfo.R;
import delta2.system.whardwareinfo.hardwareinfo.hardware.BatteryLevelReceiver;
import delta2.system.whardwareinfo.hardwareinfo.hardware.CpuStat;
import delta2.system.whardwareinfo.hardwareinfo.hardware.WifiReceiver;
import delta2.system.whardwareinfo.hardwareinfo.preferences.PreferencesHelper;

/**
 * Remote commands of the hardware module, with the same texts the previous
 * generation used:
 *
 *   info                          (answered by every module, in order)
 *   whi set notify power on|off
 *   whi set notify connection on|off
 */
public class HardwareCommands implements CommandBus.Handler {

    /** Every hardware command is addressed as "whi <command>". */
    public static final String MODULE_PREFIX = "whi ";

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

        // "info" is a shared command: every module answers it, one after another.
        // The "whi " prefix stays supported for explicitness and still selects
        // this module only.
        if (command.startsWith(MODULE_PREFIX)) command = command.substring(MODULE_PREFIX.length()).trim();
        if (command.isEmpty()) return false;

        if ("info".equals(command)) {
            reply(responder, info());
            return true;
        }

        if (command.startsWith("set notify power ")) {
            Boolean on = parseOnOff(command.substring("set notify power ".length()));
            if (on == null) return replyUsage(responder, "set notify power on|off");
            PreferencesHelper.setNotifyPower(on);
            reply(responder, "notify power = " + (on ? "on" : "off"));
            return true;
        }

        if (command.startsWith("set notify connection ")) {
            Boolean on = parseOnOff(command.substring("set notify connection ".length()));
            if (on == null) return replyUsage(responder, "set notify connection on|off");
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
            String cpu = new CpuStat().toString();
            if (cpu != null && !cpu.isEmpty()) sb.append("\n\n").append(cpu);
        } catch (Exception ignored) { }
        sb.append("\n\n").append(BatteryLevelReceiver.getBatInfo());
        sb.append("\n\n").append(WifiReceiver.getConInfo());
        return sb.toString();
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
