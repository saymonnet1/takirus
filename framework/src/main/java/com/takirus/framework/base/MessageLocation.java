package com.takirus.framework.base;

import com.takirus.framework.abstraction.MessageBase;
import com.takirus.framework.interfaces.IMessageSendFile;
import com.takirus.framework.interfaces.IMessageSendLocation;

public class MessageLocation extends MessageBase implements IMessageSendLocation {

    private String lat;
    public String GetLat(){
        return lat;
    }

    private String lon;
    public String GetLon(){
        return lon;
    }

    public MessageLocation(String lt, String ln) {
        lat = lt;
        lon = ln;
    }
}
