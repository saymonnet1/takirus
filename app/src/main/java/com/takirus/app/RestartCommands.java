package com.takirus.app;

import com.takirus.common.commands.CommandBus;

/**
 * The "restart" command: answers first, then restarts the app.
 *
 * The answer is sent before the restart because the process is killed a moment
 * later; without it the chat would just go silent.
 */
public class RestartCommands implements CommandBus.Handler {

    private final android.content.Context context;

    public RestartCommands(android.content.Context context) {
        this.context = context;
    }

    @Override
    public boolean onCommand(String raw, CommandBus.Responder responder) {
        if (raw == null) return false;

        String command = raw.trim();
        if (command.startsWith("/")) command = command.substring(1).trim();
        command = command.replaceAll("\\s+", " ").toLowerCase(java.util.Locale.US);

        if (!"restart".equals(command)) return false;

        if (responder != null) {
            responder.sendText("перезапускаюсь, вернусь через пару секунд");
        }
        AppRestart.restart(context);
        return true;
    }
}
