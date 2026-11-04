package com.takirus.framework.base;

import com.takirus.framework.abstraction.MessageBase;
import com.takirus.framework.interfaces.IMessageSendFile;

public class MessageFile extends MessageBase implements IMessageSendFile {

    private String file;
    public String GetFile(){
        return file;
    }

    private String description;
    public String GetDescription(){
        return description;
    }

    public MessageFile(String f, String d) {
        file = f;
        description = d;
    }
}
