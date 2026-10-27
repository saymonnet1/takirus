package com.dozor.framework.common;

import com.dozor.framework.base.MessageCommand;
import com.dozor.framework.base.MessageFile;
import com.dozor.framework.base.MessageLocation;
import com.dozor.framework.base.MessagePhoto;
import com.dozor.framework.base.MessageText;
import com.dozor.framework.interfaces.IMessageCommand;
import com.dozor.framework.interfaces.IMessageSendFile;
import com.dozor.framework.interfaces.IMessageSendLocation;
import com.dozor.framework.interfaces.IMessageSendPhoto;
import com.dozor.framework.interfaces.IMessageSendText;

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
}
