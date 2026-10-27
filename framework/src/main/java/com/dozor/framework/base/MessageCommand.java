package com.dozor.framework.base;

import com.dozor.framework.abstraction.MessageBase;
import com.dozor.framework.interfaces.IMessageCommand;

public class MessageCommand extends MessageBase implements IMessageCommand {

    private String command;

    public String GetCommand(){
        return command;
    }

    public MessageCommand(String c) {
        command = c;
    }
}
