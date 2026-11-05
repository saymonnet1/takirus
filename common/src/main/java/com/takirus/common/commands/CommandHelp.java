package com.takirus.common.commands;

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
            + "Кнопки под полем ввода открывают меню и панели: параметры, маску,\n"
            + "расписание и служебные действия. Команды ниже работают как раньше.\n"
            + "\n"
            + "Детектор:\n"
            + "/help — эта справка\n"
            + "/info — состояние, порог и интервалы, камера, размер, поворот\n"
            + "/start — включить детекцию\n"
            + "/stop — выключить детекцию\n"
            + "/turn — переключить детекцию\n"
            + "/photo — прислать кадр сейчас (камера включается на один кадр)\n"
            + "/photoflash — то же, но со вспышкой на время снимка\n"
            + "\n"
            + "Исключённые области (сетка 10×10, столбцы и строки 0..9):\n"
            + "/mask — кадр с сеткой, номерами и текущей маской\n"
            + "/exclude add 0,0 3,5 — исключить прямоугольник\n"
            + "/exclude remove 1 — убрать область по номеру\n"
            + "/exclude list — список областей\n"
            + "/exclude clear — очистить маску\n"
            + "/get log — файлы журналов вложением\n"
            + "/get delta — текущий порог\n"
            + "/get frame — интервал анализа кадров (мс), /set frame 400\n"
            + "/get save — мин. интервал между фото (с), /set save 2\n"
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
            + "/info — батарея, процессор, ОЗУ, накопитель, сеть, версии Android и приложения\n"
            + "/set notify power on|off — уведомления о питании\n"
            + "/set notify connection on|off — уведомления о сети\n"
            + "\n"
            + "Расписание:\n"
            + "/add at -p 5 photo — каждые 5 минут присылать фото\n"
            + "/add at -t 12:00 -p 30 turn — с 12:00 каждые 30 минут переключать детекцию\n"
            + "/add at -d 2026.11.15 -t 09:00 -p 1:30 photo — с даты, каждый 1 ч 30 мин\n"
            + "/get at — список, /del at <номер> — удалить\n"
            + "/restart — перезапустить приложение\n"


            + "Команды можно писать со слэшем или без.\n"
            + "\n"
            + "В меню бота вынесены короткие команды: /delta, /frame, /save, /camera,\n"
            + "/size, /angle, /log, /mask, /photoflash, /restart — они делают то же, что\n"
            + "/get … или соответствующая команда.";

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
            {"photoflash", "кадр со вспышкой"},
            {"mask", "кадр с сеткой и маской"},
            {"exclude", "исключённые области"},
            {"log", "прислать журналы файлами"},
            {"delta", "текущий порог"},
            {"frame", "интервал кадров, мс"},
            {"save", "интервал между фото, с"},
            {"camera", "камеры и текущая"},
            {"size", "размеры кадра"},
            {"angle", "поворот кадра"},
            {"flashon", "включить фонарик"},
            {"flashoff", "выключить фонарик"},
            {"restart", "перезапустить приложение"},
    };
}
