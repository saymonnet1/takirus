package com.takirus.app;

import android.content.Context;

import com.takirus.common.commands.CommandBus;

import java.util.Locale;

/**
 * The /fast command: keeps the process awake every few minutes so chat commands
 * are handled faster after the phone has been in Doze.
 */
public class FastResponseCommands implements CommandBus.Handler {

    public enum Action { NONE, GET, ON, OFF }

    private final Context context;

    public FastResponseCommands(Context context) {
        this.context = context;
    }

    @Override
    public boolean onCommand(String raw, CommandBus.Responder responder) {
        Action action = parse(raw);
        if (action == Action.NONE) return false;

        if (action == Action.ON || action == Action.OFF) {
            PreferencesHelper.setFastResponseEnabled(action == Action.ON);
            FastResponse.apply(context);
        }

        boolean enabled = PreferencesHelper.isFastResponseEnabled();
        if (responder != null) {
            String state = enabled ? "включён" : "выключен";
            String text = "быстрый отклик: " + state;
            if (action == Action.GET) {
                text += "\nпроверка каждые " + (FastResponse.INTERVAL_MS / 60_000L)
                        + " мин, расход батареи выше\nuse: /fast on|off";
            }
            responder.sendText(text);
        }
        return true;
    }

    /** Accepted: "fast", "get fast", "fast on", "set fast off". */
    static Action parse(String raw) {
        if (raw == null) return Action.NONE;

        String command = raw.trim();
        if (command.startsWith("/")) command = command.substring(1).trim();
        command = command.replaceAll("\\s+", " ").toLowerCase(Locale.US);

        if ("fast".equals(command) || "get fast".equals(command)) return Action.GET;

        for (String prefix : new String[]{"set fast ", "fast "}) {
            if (!command.startsWith(prefix)) continue;
            String value = command.substring(prefix.length()).trim();
            if ("on".equals(value) || "1".equals(value) || "true".equals(value)) return Action.ON;
            if ("off".equals(value) || "0".equals(value) || "false".equals(value)) return Action.OFF;
            return Action.NONE;
        }
        return Action.NONE;
    }
}
