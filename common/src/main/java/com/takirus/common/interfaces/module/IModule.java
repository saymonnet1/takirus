package com.takirus.common.interfaces.module;

import com.takirus.common.enums.ModuleState;
import com.takirus.common.interfaces.IError;
import com.takirus.common.interfaces.IInit;

public interface IModule extends IInit, IError {

    enum ModuleType { worker, transport }

    String GetModuleID();
    String GetShortName();
    String GetDescription();

    ModuleState GetModuleState();
    void SetOnModuleStateChanged(IModuleStateChanged h);

    ModuleType GetModuleType();

    void OpenSettings();

    void Start();
    void Stop();

    void SetStateNeedInit();
}

