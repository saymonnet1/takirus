package com.takirus.app;

import com.takirus.common.commands.CommandBus;

import java.util.Locale;

/**
 * Turns the "app started" chat message on and off.
 *
 * The phone notification stays as it is; this command controls only the message
 * in Telegram, which is what annoyed users when the system kept reviving the
 * service.
 */
public class ServiceCommands implements CommandBus.Handler {

    public enum Action { NONE, GET, ON, OFF }

    @Override
    public boolean onCommand(String raw, CommandBus.Responder responder) {
        Action action = parse(raw);
        if (action == Action.NONE) return false;

        if (action == Action.ON || action == Action.OFF) {
            boolean enabled = action == Action.ON;
            PreferencesHelper.setStartNoticeEnabled(enabled);
        }

        boolean enabled = PreferencesHelper.isStartNoticeEnabled();
        if (responder != null) {
            String state = enabled ? "включено" : "выключено";
            if (action == Action.GET) {
                responder.sendText("уведомление о старте: " + state
                        + "\nuse: /set start notice on|off");
            } else {
                responder.sendText("уведомление о старте: " + state);
            }
        }
        return true;
    }

    /** Accepted: "start notice", "get start notice", "set start notice on". */
    static Action parse(String raw) {
        if (raw == null) return Action.NONE;

        String command = raw.trim();
        if (command.startsWith("/")) command = command.substring(1).trim();
        command = command.replaceAll("\\s+", " ").toLowerCase(Locale.US);

        if ("start notice".equals(command) || "get start notice".equals(command)
                || "startnotice".equals(command) || "get startnotice".equals(command)) {
            return Action.GET;
        }

        for (String prefix : new String[]{"set start notice ", "start notice ",
                "set startnotice ", "startnotice "}) {
            if (!command.startsWith(prefix)) continue;
            String value = command.substring(prefix.length()).trim();
            if ("on".equals(value) || "1".equals(value) || "true".equals(value)) {
                return Action.ON;
            }
            if ("off".equals(value) || "0".equals(value) || "false".equals(value)) {
                return Action.OFF;
            }
            return Action.NONE;
        }
        return Action.NONE;
    }
}
