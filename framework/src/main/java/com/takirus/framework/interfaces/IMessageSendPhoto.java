package com.takirus.framework.interfaces;

public interface IMessageSendPhoto extends IMessageSend {
    byte[] GetRaw();
    String GetDescription();
    String GetStorageFile();
}
