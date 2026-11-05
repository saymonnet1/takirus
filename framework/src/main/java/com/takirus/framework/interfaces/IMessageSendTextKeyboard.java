package com.takirus.framework.interfaces;

/**
 * A text message that carries a reply markup.
 *
 * The framework stays free of TDLib types: the markup is an opaque object and the
 * transport casts it to TdApi.ReplyMarkup when it builds the request.
 */
public interface IMessageSendTextKeyboard extends IMessageSendText {

    Object GetReplyMarkup();
}
