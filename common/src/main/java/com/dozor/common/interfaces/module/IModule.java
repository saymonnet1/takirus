package com.dozor.common.interfaces.module;

import com.dozor.common.enums.ModuleState;
import com.dozor.common.interfaces.IError;
import com.dozor.common.interfaces.IInit;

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

