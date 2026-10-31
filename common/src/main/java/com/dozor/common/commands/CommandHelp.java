package com.dozor.common.commands;

/**
 * The single help text, in Russian, shared by the "/help" command and by the
 * message that greets a freshly paired chat.
 *
 * It lives in :common so the transport can print exactly what the detector
 * answers, instead of keeping two copies that drift apart.
 */
public final class CommandHelp {

    private CommandHelp() { }

    public static final String TEXT =
            "Такирус — команды\n"
            + "\n"
            + "Детектор:\n"
            + "/help — эта справка\n"
            + "/info — состояние, камера, порог и интервал\n"
            + "/start — включить детекцию\n"
            + "/stop — выключить детекцию\n"
            + "/turn — переключить детекцию\n"
            + "/photo — прислать кадр сейчас (камера включается на один кадр)\n"
            + "/get log — файлы журналов вложением\n"
            + "/get delta — текущий порог\n"
            + "/set delta 8 — задать порог (threshold — то же самое)\n"
            + "/get camera — список камер и текущая\n"
            + "/set camera 0 — выбрать камеру\n"
            + "/get size — доступные размеры кадра\n"
            + "/set size 2 — выбрать размер\n"
            + "/get angle — варианты поворота\n"
            + "/set angle 90 — выбрать поворот\n"
            + "/set flash on | off — фонарик камеры (можно /flashon и /flashoff)\n"
            + "\n"
            + "Устройство (включено всегда):\n"
            + "/info — батарея, процессор, сеть\n"
            + "/set notify power on|off — уведомления о питании\n"
            + "/set notify connection on|off — уведомления о сети\n"


            + "Команды можно писать со слэшем или без.\n"
            + "\n"
            + "В меню бота вынесены короткие команды: /delta, /camera, /size,\n"
            + "/angle, /log — они делают то же, что /get …";

    /**
     * The bot command menu. Telegram only accepts single-word commands
     * (a-z0-9_, up to 32 characters), so the multi-word forms stay in the text
     * help and every menu entry is a short alias that the modules understand.
     */
    public static final String[][] BOT_COMMANDS = {
            {"help", "справка по командам"},
            {"info", "состояние детектора и параметры"},
            {"start", "включить детекцию"},
            {"stop", "выключить детекцию"},
            {"turn", "переключить детекцию"},
            {"photo", "прислать кадр сейчас"},
            {"log", "прислать журналы файлами"},
            {"delta", "текущий порог"},
            {"camera", "камеры и текущая"},
            {"size", "размеры кадра"},
            {"angle", "поворот кадра"},
            {"flashon", "включить фонарик"},
            {"flashoff", "выключить фонарик"},
    };
}
