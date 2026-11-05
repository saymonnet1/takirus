package com.takirus.ttelegram.transporttelegram.transport;

import java.util.Locale;

/**
 * Maps the labels of the reply keyboard to actions.
 *
 * Kept separate from {@link BotUi} and free of Android types so the mapping is
 * covered by plain unit tests: a mistyped label would silently hide a button.
 */
final class BotLabels {

    static final String START = "start";
    static final String STOP = "stop";
    static final String PARAMS = "params";
    static final String PHOTO = "photo";
    static final String PHOTOFLASH = "photoflash";
    static final String INFO = "info";
    static final String MASK = "mask";
    static final String SCHEDULE = "schedule";
    static final String MORE = "more";
    static final String MENU = "menu";

    private BotLabels() { }

    /** Action for a message from the reply keyboard, or null when it is a command. */
    static String actionFor(String raw) {
        if (raw == null) return null;

        String text = raw.trim();
        if (text.startsWith("/")) text = text.substring(1).trim();
        // Labels may start with one or more emoji or other non-letters.
        String label = text.replaceFirst("^[^\\p{L}]+", "").toLowerCase(Locale.US).trim();

        switch (label) {
            case "старт": return START;
            case "стоп": return STOP;
            case "параметры": return PARAMS;
            case "фото": return PHOTO;
            case "со вспышкой": return PHOTOFLASH;
            case "состояние": return INFO;
            case "маска": return MASK;
            case "расписание": return SCHEDULE;
            case "ещё":
            case "еще": return MORE;
            case "меню": return MENU;
            default: return null;
        }
    }
}
