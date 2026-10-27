package com.dozor.framework.base;

import com.dozor.framework.abstraction.MessageBase;
import com.dozor.framework.interfaces.IMessageSendText;

public class MessageText extends MessageBase implements IMessageSendText {
    private String text;

    public String GetText(){
        return text;
    }

    public MessageText(String t) {
        text = t;
    }
}
