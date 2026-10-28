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
            "Дозор — команды\n"
            + "\n"
            + "Детектор:\n"
            + "/help — эта справка\n"
            + "/info — состояние, камера, порог и интервал\n"
            + "/start — включить детекцию\n"
            + "/stop — выключить детекцию\n"
            + "/turn — переключить детекцию\n"
            + "/photo — прислать кадр сейчас (камера включается на один кадр)\n"
            + "/get log — файлы журналов вложением\n"
            + "/get threshold — текущий порог\n"
            + "/set threshold 8 — задать порог (delta — то же самое)\n"
            + "/get camera — список камер и текущая\n"
            + "/set camera 0 — выбрать камеру\n"
            + "/get size — доступные размеры кадра\n"
            + "/set size 2 — выбрать размер\n"
            + "/get angle — варианты поворота\n"
            + "/set angle 90 — выбрать поворот\n"
            + "\n"
            + "Устройство (включено всегда):\n"
            + "/info — батарея, процессор, сеть\n"
            + "/set notify power on|off — уведомления о питании\n"
            + "/set notify connection on|off — уведомления о сети\n"
            + "\n"
            + "Телефония (если включена):\n"
            + "/info — состояние телефонии\n"
            + "/get proxy — состояние прокси\n"
            + "/set proxy on|off — включить или выключить прокси\n"
            + "(SMS со ссылкой на прокси настраивает и включает его)\n"
            + "\n"
            + "Команды можно писать со слэшем или без.";
}
