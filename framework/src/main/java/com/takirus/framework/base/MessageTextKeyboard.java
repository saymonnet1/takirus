package com.takirus.framework.base;

import com.takirus.framework.interfaces.IMessageSendTextKeyboard;

/** Text with a keyboard (reply or inline) attached to it. */
public class MessageTextKeyboard extends MessageText implements IMessageSendTextKeyboard {

    private final Object markup;

    public MessageTextKeyboard(String text, Object markup) {
        super(text);
        this.markup = markup;
    }

    @Override
    public Object GetReplyMarkup() {
        return markup;
    }
}
