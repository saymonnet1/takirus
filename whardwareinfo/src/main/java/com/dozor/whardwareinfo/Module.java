package com.dozor.whardwareinfo;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.ConnectivityManager;

import androidx.core.content.ContextCompat;

import com.dozor.common.commands.CommandBus;
import com.dozor.common.enums.ModuleState;
import com.dozor.common.interfaces.module.IModule;
import com.dozor.common.interfaces.module.IModuleStateChanged;
import com.dozor.framework.common.Log;
import com.dozor.framework.interfaces.ILogger;
import com.dozor.whardwareinfo.hardwareinfo.SettingsActivity;
import com.dozor.whardwareinfo.hardwareinfo.commands.HardwareCommands;
import com.dozor.whardwareinfo.hardwareinfo.hardware.BatteryLevelReceiver;
import com.dozor.whardwareinfo.hardwareinfo.hardware.WifiReceiver;
import com.dozor.whardwareinfo.hardwareinfo.preferences.PreferencesHelper;

/**
 * Hardware information module: battery, CPU and network state, plus optional
 * notifications when power or connectivity changes.
 *
 * Ported from the previous framework generation: it now implements the current
 * IModule, answers remote commands through CommandBus and publishes its
 * notifications through MessageBus (so any transport can deliver them).
 */
public class Module implements IModule {

    public static final String _MODULE_CODE = "whi";

    private static final ILogger logger = Log.Instance();

    private final Context context;

    private BatteryLevelReceiver batteryReceiver;
    private WifiReceiver wifiReceiver;
    private HardwareCommands commands;

    private IModuleStateChanged moduleStateChanged;
    private ModuleState moduleState = ModuleState.none;

    public Module(Context c) {
        context = c;
        PreferencesHelper.Init(c);
        // Keeps the processor load current, so /info and the dashboard read the
        // same value instead of measuring separately.
        com.dozor.whardwareinfo.hardwareinfo.hardware.DeviceUsage.startSampler(c);
    }

    private void setModuleState(ModuleState s) {
        moduleState = s;
        if (moduleStateChanged != null) moduleStateChanged.OnChanged();
    }

    @Override public String GetModuleID() { return "5628147e-1e1d-4008-b028-cd0f9ee0f4a6"; }
    @Override public String GetShortName() { return _MODULE_CODE; }
    @Override public String GetDescription() { return context.getString(R.string.whi_module_name); }
    @Override public ModuleState GetModuleState() { return moduleState; }
    @Override public void SetOnModuleStateChanged(IModuleStateChanged h) { moduleStateChanged = h; }
    @Override public ModuleType GetModuleType() { return ModuleType.worker; }

    @Override
    public void OpenSettings() {
        Intent s = new Intent(context, SettingsActivity.class);
        s.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(s);
    }

    @Override public void Start() { setModuleState(ModuleState.work); }
    @Override public void Stop() { setModuleState(ModuleState.stop); }
    @Override public void SetStateNeedInit() { setModuleState(ModuleState.initNeed); }

    @Override
    public void init() {
        setModuleState(ModuleState.initBegin);
        try {
            logger.info("whardwareinfo init");

            commands = new HardwareCommands(context);
            CommandBus.register(_MODULE_CODE, commands);

            BatteryLevelReceiver.init(context);
            batteryReceiver = new BatteryLevelReceiver();
            // Power connect/disconnect arrives as its own broadcast; listening to
            // BATTERY_CHANGED alone was why no power message ever appeared.
            IntentFilter batteryFilter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
            batteryFilter.addAction(Intent.ACTION_POWER_CONNECTED);
            batteryFilter.addAction(Intent.ACTION_POWER_DISCONNECTED);
            batteryFilter.addAction(Intent.ACTION_BATTERY_LOW);
            batteryFilter.addAction(Intent.ACTION_BATTERY_OKAY);
            ContextCompat.registerReceiver(context, batteryReceiver, batteryFilter,
                    ContextCompat.RECEIVER_NOT_EXPORTED);

            WifiReceiver.init(context);
            WifiReceiver.start(context);

            setModuleState(ModuleState.initFinish);
            setModuleState(ModuleState.work);
        } catch (Throwable ex) {
            logger.error(ex);
            setModuleState(ModuleState.error);
        }
    }

    @Override
    public void destroy() {
        logger.info("whardwareinfo destroy");
        CommandBus.unregister(_MODULE_CODE);

        try {
            if (batteryReceiver != null) context.unregisterReceiver(batteryReceiver);
        } catch (Exception ignored) { }


        BatteryLevelReceiver.destroy();
        WifiReceiver.destroy();

        batteryReceiver = null;
        wifiReceiver = null;
        commands = null;
        moduleState = ModuleState.none;
    }

    @Override
    public void OnError(Exception ex) {
        logger.error(ex);
        setModuleState(ModuleState.error);
    }
}
