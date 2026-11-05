package com.takirus.framework.common;

import com.takirus.framework.base.MessageCommand;
import com.takirus.framework.base.MessageFile;
import com.takirus.framework.base.MessageLocation;
import com.takirus.framework.base.MessagePhoto;
import com.takirus.framework.base.MessageText;
import com.takirus.framework.base.MessageTextKeyboard;
import com.takirus.framework.interfaces.IMessageCommand;
import com.takirus.framework.interfaces.IMessageSendFile;
import com.takirus.framework.interfaces.IMessageSendLocation;
import com.takirus.framework.interfaces.IMessageSendPhoto;
import com.takirus.framework.interfaces.IMessageSendText;

public class MessageFactory {

    public static IMessageCommand GetMessageCommand(String command){
        return new MessageCommand(command);
    }

    public static IMessageSendFile GetMessageSendFile(String file, String description){
        return new MessageFile(file, description);
    }

    public static IMessageSendLocation GetMessageSendLocation(String lat, String lon){
        return new MessageLocation(lat, lon);
    }

    public static IMessageSendPhoto GetMessageSendPhoto(byte[] raw, String description){
        return new MessagePhoto(raw, description);
    }

    public static IMessageSendText GetMessageSendText(String text){
        return new MessageText(text);
    }

    /** Text with a keyboard: reply markup or inline markup, opaque for the framework. */
    public static IMessageSendText GetMessageSendText(String text, Object replyMarkup){
        return new MessageTextKeyboard(text, replyMarkup);
    }
}
