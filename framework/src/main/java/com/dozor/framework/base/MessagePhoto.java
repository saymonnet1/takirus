package com.dozor.framework.base;

import com.dozor.framework.abstraction.MessageBase;
import com.dozor.framework.interfaces.IMessageSendFile;
import com.dozor.framework.interfaces.IMessageSendPhoto;

public class MessagePhoto extends MessageBase implements IMessageSendPhoto {

    private String file = null;

    private byte[] raw;
    public byte[] GetRaw(){
        return raw;
    }

    private String description;
    public String GetDescription(){
        return description;
    }

    public MessagePhoto(byte[] r, String d) {
        raw = r;
        description = d;
    }

    public String GetStorageFile(){
        return "";
    }
}
