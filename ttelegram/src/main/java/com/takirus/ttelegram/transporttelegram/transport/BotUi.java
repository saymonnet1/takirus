package com.takirus.ttelegram.transporttelegram.transport;

import com.takirus.common.proxy.ProxyEntry;
import com.takirus.common.proxy.ProxySettings;

import org.drinkless.tdlib.TdApi;

import java.util.List;
import java.util.Locale;

/**
 * Button-driven control of the bot.
 *
 * Reply keyboard: nine permanent buttons for daily work. Inline panels: parameters,
 * mask, schedule and the "more" menu, each edited in place so the chat does not fill
 * with obsolete menus. Every action still ends up in the ordinary CommandBus, so the
 * buttons and the text commands can never drift apart.
 */
public class BotUi {

    private static final String BACK_ROW = "⬅️ Назад";

    private final TelegramTransport transport;

    public BotUi(TelegramTransport transport) {
        this.transport = transport;
    }

    //region reply keyboard

    /** The persistent menu under the input field. */
    public static TdApi.ReplyMarkup mainKeyboard() {
        String[][] labels = {
                {"▶️ Старт", "⏹ Стоп", "⚙️ Параметры"},
                {"📷 Фото", "🔦 Со вспышкой", "📊 Состояние"},
                {"🎭 Маска", "⏰ Расписание", "➕ Ещё"}
        };

        TdApi.KeyboardButton[][] rows = new TdApi.KeyboardButton[labels.length][];
        for (int r = 0; r < labels.length; r++) {
            rows[r] = new TdApi.KeyboardButton[labels[r].length];
            for (int c = 0; c < labels[r].length; c++) {
                rows[r][c] = new TdApi.KeyboardButton(labels[r][c], 0, null,
                        new TdApi.KeyboardButtonTypeText());
            }
        }
        return new TdApi.ReplyMarkupShowKeyboard(rows, true, true, false, false, false, null);
    }

    /**
     * Recognises the reply-keyboard labels. Emoji are stripped first, so both the
     * label and the bare word work; the text is then mapped to the same command the
     * user would type.
     */
    public boolean onText(String raw) {
        String action = BotLabels.actionFor(raw);
        if (action == null) return false;

        switch (action) {
            case BotLabels.START:
                transport.runUiCommand("start");
                break;
            case BotLabels.STOP:
                transport.runUiCommand("stop");
                break;
            case BotLabels.PHOTO:
                transport.runUiCommand("photo");
                break;
            case BotLabels.PHOTOFLASH:
                transport.runUiCommand("photoflash");
                break;
            case BotLabels.INFO:
                transport.runUiCommand("info");
                break;
            case BotLabels.PARAMS:
                showParams();
                break;
            case BotLabels.MASK:
                transport.runUiCommand("mask");
                showMask();
                break;
            case BotLabels.SCHEDULE:
                showSchedule();
                break;
            case BotLabels.MORE:
                showMore();
                break;
            case BotLabels.MENU:
                transport.sendTextWithKeyboard("Меню", mainKeyboard());
                break;
            default:
                return false;
        }
        return true;
    }

    //endregion

    //region panels

    private void showParams() {
        TdApi.ReplyMarkupInlineKeyboard kb = keyboard(new String[][]{
                {"Порог 2", "d:2", "Порог 5", "d:5", "Порог 8", "d:8"},
                {"Порог 12", "d:12", "Порог 20", "d:20", "Порог 30", "d:30"},
                {"Кадры 100", "f:100", "Кадры 200", "f:200", "Кадры 400", "f:400", "Кадры 1000", "f:1000"},
                {"Фото 0 с", "s:0", "Фото 1 с", "s:1", "Фото 5 с", "s:5", "Фото 30 с", "s:30"},
                {BACK_ROW, "back"}
        });
        transport.sendTextWithKeyboard(
                "⚙️ Параметры детектора\n\n"
                        + "Порог: чем меньше, тем чувствительнее.\n"
                        + "Кадры: как часто сравниваются кадры, мс.\n"
                        + "Фото: не чаще одного события в указанное число секунд (0 — каждое).\n\n"
                        + "Текущие значения — в «Состояние».", kb);
    }

    private void showMask() {
        TdApi.ReplyMarkupInlineKeyboard kb = keyboard(new String[][]{
                {"🖼 Кадр с маской", "m:show", "📋 Список", "m:list"},
                {"🧹 Очистить", "m:clear", "➕ Как добавить", "m:add"},
                {BACK_ROW, "back"}
        });
        transport.sendTextWithKeyboard(
                "🎭 Маска 10×10\n\nИсключённые клетки не участвуют в подсчёте движения.\n"
                        + "Кадр с сеткой покажет, что уже исключено.", kb);
    }

    private void showSchedule() {
        TdApi.ReplyMarkupInlineKeyboard kb = keyboard(new String[][]{
                {"📋 Список задач", "a:list", "➕ Как добавить", "a:add"},
                {"Удалить 1", "a:del:1", "Удалить 2", "a:del:2", "Удалить 3", "a:del:3"},
                {"Удалить 4", "a:del:4", "Удалить 5", "a:del:5"},
                {BACK_ROW, "back"}
        });
        transport.sendTextWithKeyboard(
                "⏰ Расписание\n\nКоманды выполняются повторно через заданный интервал.\n"
                        + "Номер задачи смотрите в «Список задач».", kb);
    }

    private void showMore() {
        TdApi.ReplyMarkupInlineKeyboard kb = keyboard(new String[][]{
                {"🌐 Прокси", "more:proxy", "🔦 Фонарик", "more:flash"},
                {"📜 Журналы", "more:logs", "ℹ️ Справка", "more:help"},
                {"📷 Камеры", "more:cams", "🖼 Размер", "more:size", "🔄 Поворот", "more:angle"},
                {"🔄 Перезапуск", "more:restart"}
        });
        transport.sendTextWithKeyboard("➕ Ещё — служебные действия.", kb);
    }

    private void showFlash() {
        TdApi.ReplyMarkupInlineKeyboard kb = keyboard(new String[][]{
                {"🔦 Включить", "fl:on", "Выключить", "fl:off"},
                {BACK_ROW, "back"}
        });
        transport.sendTextWithKeyboard("🔦 Фонарик камеры (подсветка).", kb);
    }

    private void showRestart() {
        TdApi.ReplyMarkupInlineKeyboard kb = keyboard(new String[][]{
                {"✅ Перезапустить", "rs:yes", "❌ Отмена", "back"}
        });
        transport.sendTextWithKeyboard(
                "🔄 Перезапуск приложения\n\nОкно приложения закроется, служба поднимется "
                        + "заново, в чат придёт «Такирус запущен».", kb);
    }

    private void showProxy() {
        List<ProxyEntry> entries = ProxySettings.getEntries();
        String activeId = ProxySettings.getActiveId();

        StringBuilder sb = new StringBuilder("🌐 Прокси\n\n");
        sb.append(ProxySettings.isEnabled() ? "Использовать прокси: да" : "Использовать прокси: нет");
        sb.append('\n');
        if (entries.isEmpty()) {
            sb.append("Список пуст.\n");
        }

        java.util.List<String[]> rows = new java.util.ArrayList<>();
        for (int i = 0; i < entries.size(); i++) {
            ProxyEntry entry = entries.get(i);
            boolean active = entry.id.equals(activeId);
            String status;
            if (entry.lastOk == null) status = "не проверен";
            else if (entry.lastOk) status = entry.lastPingMs + " мс";
            else status = "нет ответа";

            sb.append(active ? "✅ " : "▫️ ")
                    .append(ProxyEntry.typeLabel(entry.type)).append(' ')
                    .append(entry.host).append(':').append(entry.port)
                    .append(" · ").append(status).append('\n');

            if (!active) {
                rows.add(new String[]{"Сделать активным: " + entry.host, "px:a:" + i});
            }
        }
        rows.add(new String[]{"🔄 Проверить все", "px:check"});
        rows.add(new String[]{BACK_ROW, "back"});

        transport.sendTextWithKeyboard(sb.toString(), keyboard(rows.toArray(new String[0][])));
    }

    //endregion

    //region callbacks

    /** Handles a button press; the panel is edited in place when possible. */
    public void onCallback(TdApi.UpdateNewCallbackQuery query) {
        if (query == null || !(query.payload instanceof TdApi.CallbackQueryPayloadData)) return;
        if (!transport.isBoundChat(query.chatId)) return;

        String data;
        try {
            data = new String(((TdApi.CallbackQueryPayloadData) query.payload).data,
                    java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception e) {
            return;
        }

        String toast = null;
        String panelText = null;
        TdApi.ReplyMarkupInlineKeyboard panelKb = null;

        if ("back".equals(data)) {
            panelText = "➕ Ещё — служебные действия.";
            panelKb = moreKeyboard();
        } else if (data.startsWith("d:")) {
            String value = data.substring(2);
            transport.runUiCommand("set delta " + value);
            toast = "порог = " + value;
        } else if (data.startsWith("f:")) {
            String value = data.substring(2);
            transport.runUiCommand("set frame " + value);
            toast = "кадры = " + value + " мс";
        } else if (data.startsWith("s:")) {
            String value = data.substring(2);
            transport.runUiCommand("set save " + value);
            toast = "фото не чаще " + value + " с";
        } else if (data.startsWith("m:")) {
            String what = data.substring(2);
            if ("show".equals(what)) {
                transport.runUiCommand("mask");
                toast = "кадр отправлен";
            } else if ("list".equals(what)) {
                transport.runUiCommand("exclude list");
            } else if ("clear".equals(what)) {
                transport.runUiCommand("exclude clear");
                toast = "маска очищена";
            } else if ("add".equals(what)) {
                transport.sendPlainText("Как добавить область: отправьте\n"
                        + "exclude add 0,0 3,5 — столбцы 0–3, строки 0–5\n"
                        + "или нажмите «Кадр с маской», чтобы увидеть сетку и номера.");
            }
        } else if (data.startsWith("a:")) {
            String what = data.substring(2);
            if ("list".equals(what)) {
                transport.runUiCommand("get at");
            } else if ("add".equals(what)) {
                transport.sendPlainText("Как добавить задачу:\n"
                        + "add at -p 5 photo — каждые 5 минут фото\n"
                        + "add at -t 12:00 -p 30 turn — с 12:00 каждые 30 минут\n"
                        + "add at -d 2026.11.15 -t 09:00 -p 1:30 photo — с даты, раз в 1 ч 30 мин");
            } else if (what.startsWith("del:")) {
                String number = what.substring(4);
                transport.runUiCommand("del at " + number);
                toast = "удаляю №" + number;
            }
        } else if ("more:restart".equals(data)) {
            panelText = "🔄 Перезапуск приложения\n\nОкно закроется, служба поднимется заново.";
            panelKb = keyboard(new String[][]{
                    {"✅ Перезапустить", "rs:yes", "❌ Отмена", "back"}
            });
        } else if ("rs:yes".equals(data)) {
            transport.runUiCommand("restart");
            toast = "перезапускаюсь";
        } else if ("more:proxy".equals(data)) {
            showProxy();
        } else if ("more:flash".equals(data)) {
            showFlash();
        } else if ("more:logs".equals(data)) {
            transport.runUiCommand("get log");
        } else if ("more:help".equals(data)) {
            transport.runUiCommand("help");
        } else if ("more:cams".equals(data)) {
            transport.runUiCommand("get camera");
        } else if ("more:size".equals(data)) {
            transport.runUiCommand("get size");
        } else if ("more:angle".equals(data)) {
            transport.runUiCommand("get angle");
        } else if ("fl:on".equals(data)) {
            transport.runUiCommand("flashon");
            toast = "фонарик включён";
        } else if ("fl:off".equals(data)) {
            transport.runUiCommand("flashoff");
            toast = "фонарик выключен";
        } else if ("px:check".equals(data)) {
            transport.checkAllProxies();
            toast = "проверяю прокси";
        } else if (data.startsWith("px:a:")) {
            try {
                int index = Integer.parseInt(data.substring("px:a:".length()));
                transport.activateProxyAt(index);
                toast = "активный прокси изменён";
            } catch (Exception ignored) { }
        }

        transport.answerCallback(query.chatId, query.messageId,
                toast == null ? "" : toast);

        if (panelText != null) {
            transport.editPanel(query.chatId, query.messageId, panelText, panelKb);
        }
    }

    private TdApi.ReplyMarkupInlineKeyboard moreKeyboard() {
        return keyboard(new String[][]{
                {"🌐 Прокси", "more:proxy", "🔦 Фонарик", "more:flash"},
                {"📜 Журналы", "more:logs", "ℹ️ Справка", "more:help"},
                {"📷 Камеры", "more:cams", "🖼 Размер", "more:size", "🔄 Поворот", "more:angle"},
                {"🔄 Перезапуск", "more:restart"}
        });
    }

    //endregion

    //region helpers

    /** Builds an inline keyboard from pairs "label, callback, label, callback…". */
    private TdApi.ReplyMarkupInlineKeyboard keyboard(String[][] rows) {
        TdApi.InlineKeyboardButton[][] result = new TdApi.InlineKeyboardButton[rows.length][];
        for (int r = 0; r < rows.length; r++) {
            String[] row = rows[r];
            int count = row.length / 2;
            result[r] = new TdApi.InlineKeyboardButton[count];
            for (int c = 0; c < count; c++) {
                byte[] payload = row[c * 2 + 1].getBytes(java.nio.charset.StandardCharsets.UTF_8);
                result[r][c] = new TdApi.InlineKeyboardButton(row[c * 2], 0, null,
                        new TdApi.InlineKeyboardButtonTypeCallback(payload));
            }
        }
        return new TdApi.ReplyMarkupInlineKeyboard(result, false);
    }

    //endregion
}
