package com.takirus.framework.base;

import com.takirus.framework.abstraction.MessageBase;
import com.takirus.framework.interfaces.IMessageSendText;

public class MessageText extends MessageBase implements IMessageSendText {
    private String text;

    public String GetText(){
        return text;
    }

    public MessageText(String t) {
        text = t;
    }
}
