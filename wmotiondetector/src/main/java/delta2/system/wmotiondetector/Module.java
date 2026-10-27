package delta2.system.wmotiondetector;

import android.content.Context;
import android.content.Intent;

import delta2.system.common.enums.ModuleState;
import delta2.system.common.interfaces.module.IModule;
import delta2.system.common.interfaces.module.IModuleStateChanged;
import delta2.system.framework.common.Log;
import delta2.system.framework.interfaces.ILogger;
import delta2.system.common.commands.CommandBus;
import delta2.system.wmotiondetector.motiondetector.Detector.MDManager;
import delta2.system.wmotiondetector.motiondetector.Mediator.MediatorMD;
import delta2.system.wmotiondetector.motiondetector.SettingsActivity;
import delta2.system.wmotiondetector.motiondetector.commands.DetectorCommands;

public class Module implements IModule {

    public static final String _MODULE_CODE = "wmd";

    private static final ILogger logger = Log.Instance();

    private final Context context;
    private MDManager manager;
    private DetectorCommands commandHandler;
    private IModuleStateChanged moduleStateChanged;
    private ModuleState moduleState = ModuleState.none;

    public Module(Context c) { context = c; }

    private void setModuleState(ModuleState s) {
        moduleState = s;
        if (moduleStateChanged != null) moduleStateChanged.OnChanged();
    }

    @Override public String GetModuleID()    { return "b2deddf0-3917-40d6-9117-9a98c7be0bcc"; }
    @Override public String GetShortName()   { return _MODULE_CODE; }
    @Override public String GetDescription() { return context.getString(R.string.wmd_module_name); }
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
    @Override public void Stop()  { setModuleState(ModuleState.stop); }
    @Override public void SetStateNeedInit() { setModuleState(ModuleState.initNeed); }

    @Override
    public void init() {
        setModuleState(ModuleState.initBegin);
        try {
            logger.info("wmotiondetector init");
            manager = new MDManager(context);

            commandHandler = new DetectorCommands(context);
            CommandBus.register(_MODULE_CODE, commandHandler);
            setModuleState(ModuleState.initFinish);
            setModuleState(ModuleState.work);
        } catch (Exception ex) {
            OnError(ex);
        }
    }

    @Override
    public void destroy() {
        try {
            logger.info("wmotiondetector destroy");
            CommandBus.unregister(_MODULE_CODE);
            MediatorMD.onDestroy();
            if (manager != null) manager.onDestroy();
        } catch (Exception ex) {
            logger.error(ex);
        } finally {
            manager = null;
            moduleState = ModuleState.none;
        }
    }

    @Override
    public void OnError(Exception ex) {
        logger.error(ex);
        setModuleState(ModuleState.error);
    }
}

