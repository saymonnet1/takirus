package com.takirus.framework.base;

import com.takirus.framework.abstraction.MessageBase;
import com.takirus.framework.interfaces.IMessageCommand;

public class MessageCommand extends MessageBase implements IMessageCommand {

    private String command;

    public String GetCommand(){
        return command;
    }

    public MessageCommand(String c) {
        command = c;
    }
}
