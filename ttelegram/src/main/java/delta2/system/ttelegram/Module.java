package delta2.system.ttelegram;

import android.content.Context;
import android.content.Intent;

import delta2.system.common.enums.ModuleState;
import delta2.system.common.messages.MessageBus;
import delta2.system.common.proxy.ProxySettings;
import delta2.system.common.interfaces.module.IModule;
import delta2.system.common.interfaces.module.IModuleStateChanged;
import delta2.system.framework.common.Log;
import delta2.system.framework.interfaces.ILogger;
import delta2.system.framework.interfaces.IMessage;
import delta2.system.framework.interfaces.IMessageReceiver;
import delta2.system.framework.interfaces.IMessageSend;
import delta2.system.ttelegram.transporttelegram.SettingsActivity;
import delta2.system.ttelegram.transporttelegram.preferences.PreferencesHelper;
import delta2.system.ttelegram.transporttelegram.transport.TelegramTransport;

/**
 * Telegram transport as a resident module (userbot: TDLib login by phone
 * number, no Bot API).
 *
 * The module id is stable because per-module settings are stored under it.
 */
public class Module implements IModule, IMessageReceiver {

    public static final String _MODULE_CODE = "ttm";

    private static final ILogger logger = Log.Instance();

    private final Context context;
    private TelegramTransport transport;

    /** Everything published on MessageBus is delivered through this transport. */
    private final ProxySettings.Listener proxyListener = new ProxySettings.Listener() {
        @Override
        public void onProxyChanged() {
            if (transport != null) transport.applyProxyFromPreferences();
        }
    };

    private final MessageBus.Sender messageSender = new MessageBus.Sender() {
        @Override
        public void send(IMessageSend msg) {
            if (transport != null) transport.SendMessage(msg);
        }
    };

    private IModuleStateChanged moduleStateChanged;
    private ModuleState moduleState = ModuleState.none;

    public Module(Context c) {
        context = c;
        PreferencesHelper.Init(c);
    }

    private void setModuleState(ModuleState s) {
        moduleState = s;
        if (moduleStateChanged != null) moduleStateChanged.OnChanged();
    }

    @Override public String GetModuleID() { return "4568e9c7-f547-41c2-9cd0-8187a4aa32b7"; }
    @Override public String GetShortName() { return _MODULE_CODE; }
    @Override public String GetDescription() { return context.getString(R.string.ttm_module_name); }
    @Override public ModuleState GetModuleState() { return moduleState; }
    @Override public void SetOnModuleStateChanged(IModuleStateChanged h) { moduleStateChanged = h; }
    @Override public ModuleType GetModuleType() { return ModuleType.transport; }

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
            logger.info("ttelegram init");
            ProxySettings.init(context);
            transport = new TelegramTransport(context, this);
            MessageBus.registerSender(messageSender);
            // Another module may switch the proxy on or off: apply it immediately.
            ProxySettings.addListener(proxyListener);
            transport.connect();
            setModuleState(ModuleState.work);
        } catch (Throwable ex) {
            // UnsatisfiedLinkError from the native TDLib is an Error, not an Exception:
            // a missing .so must degrade the module, not kill the process.
            logger.error(ex);
            setModuleState(ModuleState.error);
        }
    }

    @Override
    public void destroy() {
        try {
            logger.info("ttelegram destroy");
            MessageBus.unregisterSender(messageSender);
            ProxySettings.removeListener(proxyListener);
            delta2.system.ttelegram.transporttelegram.LoginActivity.clearTransport();
            if (transport != null) transport.destroy();
        } catch (Throwable ex) {
            logger.error(ex);
        } finally {
            transport = null;
            moduleState = ModuleState.none;
        }
    }

    @Override
    public void OnError(Exception ex) {
        logger.error(ex);
        setModuleState(ModuleState.error);
    }

    /** Incoming Telegram messages; command routing is added with the transport work. */
    @Override
    public void OnReceiveMessage(IMessage msg) {
        logger.debug("ttelegram received message: " + msg);
    }
}