package delta2.system.common.commands;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Minimal command bus between transports and worker modules.
 *
 * The previous generation routed commands through IBus + ICommandManager +
 * ExeCmdManager. That whole stack is gone, so this keeps the same idea with a
 * fraction of the code: a transport dispatches a text command, the module that
 * registered for it executes it and answers through the responder.
 *
 * Command texts are kept compatible with the old detector ("start", "stop",
 * "info", "set delta 12", "get camera", ...), so nothing has to be relearned.
 */
public final class CommandBus {

    /** How a module answers back to whoever sent the command. */
    public interface Responder {
        void sendText(String text);
        void sendPhoto(byte[] jpg, String caption);
    }

    /** A module that understands commands. */
    public interface Handler {
        /** @return true if the command was recognised and handled. */
        boolean onCommand(String command, Responder responder);
    }

    private static final Map<String, Handler> HANDLERS = new ConcurrentHashMap<>();

    private CommandBus() { }

    public static void register(String moduleCode, Handler handler) {
        if (moduleCode != null && handler != null) HANDLERS.put(moduleCode, handler);
    }

    public static void unregister(String moduleCode) {
        if (moduleCode != null) HANDLERS.remove(moduleCode);
    }

    /**
     * Offers the command to every registered module. Returns true when at least
     * one of them handled it.
     */
    public static boolean dispatch(String command, Responder responder) {
        if (command == null) return false;
        boolean handled = false;
        for (Handler handler : HANDLERS.values()) {
            try {
                if (handler.onCommand(command, responder)) handled = true;
            } catch (Exception ignored) {
                // One broken module must not swallow commands for the others.
            }
        }
        return handled;
    }
}
