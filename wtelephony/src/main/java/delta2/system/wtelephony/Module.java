package delta2.system.wtelephony;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.provider.Telephony;

import androidx.core.content.ContextCompat;

import delta2.system.common.commands.CommandBus;
import delta2.system.common.enums.ModuleState;
import delta2.system.common.interfaces.module.IModule;
import delta2.system.common.interfaces.module.IModuleStateChanged;
import delta2.system.common.proxy.ProxySettings;
import delta2.system.framework.common.Log;
import delta2.system.framework.interfaces.ILogger;
import delta2.system.wtelephony.telephony.SmsReceiver;
import delta2.system.wtelephony.telephony.SettingsActivity;
import delta2.system.wtelephony.telephony.commands.TelephonyCommands;
import delta2.system.wtelephony.telephony.preferences.PreferencesHelper;

/**
 * Telephony module, ported from the previous generation.
 *
 * It adds an SMS channel next to the data channel: commands can be sent by SMS
 * from the configured number, incoming SMS can be forwarded to the chat, and a
 * proxy link received by SMS configures and enables the proxy for the Telegram
 * transport.
 *
 * The module is a worker, so it does not start until the user enables it.
 */
public class Module implements IModule {

    public static final String _MODULE_CODE = "tph";

    private static final ILogger logger = Log.Instance();

    private final Context context;

    private SmsReceiver smsReceiver;
    private TelephonyCommands commands;

    private IModuleStateChanged moduleStateChanged;
    private ModuleState moduleState = ModuleState.none;

    public Module(Context c) {
        context = c;
        ProxySettings.init(c);
        PreferencesHelper.Init(c);
    }

    private void setModuleState(ModuleState s) {
        moduleState = s;
        if (moduleStateChanged != null) moduleStateChanged.OnChanged();
    }

    @Override public String GetModuleID() { return "fbcc4a56-4209-49da-9d5f-a1e525d69032"; }
    @Override public String GetShortName() { return _MODULE_CODE; }
    @Override public String GetDescription() { return context.getString(R.string.tph_module_name); }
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
            logger.info("wtelephony init");

            ProxySettings.init(context);
            PreferencesHelper.Init(context);

            commands = new TelephonyCommands(context);
            CommandBus.register(_MODULE_CODE, commands);

            if (hasSmsPermission()) {
                smsReceiver = new SmsReceiver(context);
                ContextCompat.registerReceiver(context, smsReceiver,
                        new IntentFilter(Telephony.Sms.Intents.SMS_RECEIVED_ACTION),
                        ContextCompat.RECEIVER_NOT_EXPORTED);
            } else {
                logger.warn("wtelephony: SMS permissions are not granted, the SMS channel is off");
            }

            setModuleState(ModuleState.initFinish);
            setModuleState(ModuleState.work);
        } catch (Throwable ex) {
            logger.error(ex);
            setModuleState(ModuleState.error);
        }
    }

    private boolean hasSmsPermission() {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.RECEIVE_SMS)
                == PackageManager.PERMISSION_GRANTED
                && ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS)
                == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public void destroy() {
        logger.info("wtelephony destroy");
        CommandBus.unregister(_MODULE_CODE);

        try {
            if (smsReceiver != null) context.unregisterReceiver(smsReceiver);
        } catch (Exception ignored) { }

        smsReceiver = null;
        commands = null;
        moduleState = ModuleState.none;
    }

    @Override
    public void OnError(Exception ex) {
        logger.error(ex);
        setModuleState(ModuleState.error);
    }
}
