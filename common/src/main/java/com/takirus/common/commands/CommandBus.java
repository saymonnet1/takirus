package com.takirus.common.commands;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Minimal command bus between transports and worker modules.
 *
 * The previous generation routed commands through IBus + ICommandManager +
 * ExeCmdManager. That whole stack is gone, so this keeps the same idea with a
 * fraction of the code: a transport dispatches a text command, every module
 * that recognises it executes it and answers through the responder.
 *
 * Handlers are kept in registration order, so a command shared by several
 * modules (for example "info") produces one answer per module, in a stable
 * order: detector first, then the hardware module.
 *
 * Command texts are kept compatible with the old detector ("start", "stop",
 * "info", "set delta 12", "get camera", ...), so nothing has to be relearned.
 */
public final class CommandBus {

    /** How a module answers back to whoever sent the command. */
    public interface Responder {
        void sendText(String text);
        void sendPhoto(byte[] jpg, String caption);

        /** Sends a file from disk, e.g. a log; transports that cannot do it ignore it. */
        void sendFile(String path, String caption);
    }

    /** A module that understands commands. */
    public interface Handler {
        /** @return true if the command was recognised and handled. */
        boolean onCommand(String command, Responder responder);
    }

    /**
     * A handler that needs the original text, not the lower-cased form: proxy
     * links, URLs and passwords are case-sensitive.
     */
    public interface RawHandler extends Handler { }

    private static final class Entry {
        final String moduleCode;
        final Handler handler;

        Entry(String moduleCode, Handler handler) {
            this.moduleCode = moduleCode;
            this.handler = handler;
        }
    }

    private static final List<Entry> HANDLERS = new CopyOnWriteArrayList<>();

    private CommandBus() { }

    /** Registration order is preserved: it defines the answer order. */
    public static void register(String moduleCode, Handler handler) {
        if (moduleCode == null || handler == null) return;
        for (Entry entry : HANDLERS) {
            if (moduleCode.equals(entry.moduleCode)) {
                HANDLERS.remove(entry);
                break;
            }
        }
        HANDLERS.add(new Entry(moduleCode, handler));
    }

    public static void unregister(String moduleCode) {
        if (moduleCode == null) return;
        for (Entry entry : HANDLERS) {
            if (moduleCode.equals(entry.moduleCode)) {
                HANDLERS.remove(entry);
                return;
            }
        }
    }

    /**
     * Offers the command to every registered module, in registration order.
     * A shared command, such as "info", is answered by each module that
     * recognises it.
     *
     * @return true when at least one module handled the command.
     */
    public static boolean dispatch(String raw, Responder responder) {
        if (raw == null) return false;
        String command = normalize(raw);
        if (command.isEmpty()) return false;

        boolean handled = false;
        for (Entry entry : HANDLERS) {
            try {
                String text = entry.handler instanceof RawHandler ? rawCommand(raw) : command;
                if (entry.handler.onCommand(text, responder)) handled = true;
            } catch (Exception ignored) {
                // One broken module must not swallow commands for the others.
            }
        }
        return handled;
    }

    /** Trims the slash and the edges but keeps the case of the arguments. */
    private static String rawCommand(String raw) {
        String command = raw.trim();
        while (command.startsWith("/")) command = command.substring(1).trim();
        return command;
    }

    /**
     * Telegram-style commands: "/info", "info" and "  /INFO " all mean the same
     * thing, so the trailing text is trimmed, the leading slash dropped and
     * inner whitespace collapsed.
     */
    private static String normalize(String raw) {
        String command = raw.trim();
        while (command.startsWith("/")) command = command.substring(1).trim();
        command = command.replaceAll("\\s+", " ");
        return command.toLowerCase(Locale.ROOT);
    }
}
