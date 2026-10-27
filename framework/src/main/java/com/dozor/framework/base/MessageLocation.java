package com.dozor.framework.base;

import com.dozor.framework.abstraction.MessageBase;
import com.dozor.framework.interfaces.IMessageSendFile;
import com.dozor.framework.interfaces.IMessageSendLocation;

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
