package com.takirus.ttelegram.transporttelegram.transport;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** Reply-keyboard labels, checked without a device. */
public class BotLabelsTest {

    @Test
    public void labelsWithEmojiAreRecognised() {
        assertEquals(BotLabels.START, BotLabels.actionFor("▶️ Старт"));
        assertEquals(BotLabels.STOP, BotLabels.actionFor("⏹ Стоп"));
        assertEquals(BotLabels.PARAMS, BotLabels.actionFor("⚙️ Параметры"));
        assertEquals(BotLabels.PHOTO, BotLabels.actionFor("📷 Фото"));
        assertEquals(BotLabels.PHOTOFLASH, BotLabels.actionFor("🔦 Со вспышкой"));
        assertEquals(BotLabels.INFO, BotLabels.actionFor("📊 Состояние"));
        assertEquals(BotLabels.MASK, BotLabels.actionFor("🎭 Маска"));
        assertEquals(BotLabels.SCHEDULE, BotLabels.actionFor("⏰ Расписание"));
        assertEquals(BotLabels.MORE, BotLabels.actionFor("➕ Ещё"));
    }

    @Test
    public void bareWordsWorkToo() {
        assertEquals(BotLabels.START, BotLabels.actionFor("старт"));
        assertEquals(BotLabels.MORE, BotLabels.actionFor("еще"));
        assertEquals(BotLabels.MENU, BotLabels.actionFor("Меню"));
    }

    @Test
    public void ordinaryCommandsAreNotSwallowed() {
        assertNull(BotLabels.actionFor("photo"));
        assertNull(BotLabels.actionFor("info"));
        assertNull(BotLabels.actionFor("set delta 8"));
        assertNull(BotLabels.actionFor(""));
        assertNull(BotLabels.actionFor(null));
    }
}
