package delta2.system.delta2system;

import android.content.Context;

import java.util.ArrayList;

import delta2.system.common.interfaces.module.IModule;
import delta2.system.framework.common.Log;
import delta2.system.framework.interfaces.ILogger;

/**
 * Owns module lifetime.
 *
 * Modules are created once when the service starts and stay in the registry
 * forever; switching a module off only destroys its runtime (camera released,
 * timers stopped) and keeps the entry, so the module can be switched back on
 * and its settings stay reachable. A future transport module will drive the
 * same entries remotely.
 *
 * Turning detection on and off is a runtime flag inside the module, not a
 * lifecycle operation.
 */
public class ModuleManager {

    private final Context context;

    protected ILogger logger = Log.Instance();

    /** Every known module, enabled or not: this is the registry. */
    private final ArrayList<IModule> modules = new ArrayList<>();
    /** Modules with a live runtime; this is what the main screen lists. */
    private final ArrayList<IModule> running = new ArrayList<>();

    /** Module list events are raised on state changes only; the UI polls its own
     *  status line while it is visible. */
    private INotifyChanged notifyChanged;
    public void SetNotifyChanged(INotifyChanged n){ notifyChanged = n; }

    private void NotifyChanged(){
        if (notifyChanged != null)
            notifyChanged.OnNotifyChanged();
    }

    public ModuleManager(Context c){
        context = c != null ? c.getApplicationContext() : null;

        modules.add(new delta2.system.wmotiondetector.Module(context));
        modules.add(new delta2.system.ttelegram.Module(context));
        modules.add(new delta2.system.whardwareinfo.Module(context));
        modules.add(new delta2.system.wtelephony.Module(context));

        // Fresh installs and the first launch after this build start with every
        // module off; the user enables what they need from the list.
        if (!PreferencesHelper.isModuleDefaultsApplied()) {
            for (IModule m : modules) PreferencesHelper.setIsActiveModule(m.GetModuleID(), false);
            PreferencesHelper.setModuleDefaultsApplied();
        }

        for (IModule m : modules) {
            // Transport modules are opt-in: they open network sessions and a
            // broken TDLib must not break startup. The user enables them from
            // the module list.
            if (m.GetModuleType() == IModule.ModuleType.worker
                    && PreferencesHelper.getIsActiveModule(m.GetModuleID())) {
                running.add(m);
            }
        }
    }

    public ArrayList<IModule> GetAllModules(){ return modules; }

    /** Modules that are switched on; the main screen lists these. */
    public ArrayList<IModule> GetModules(){ return running; }

    public boolean CheckExistsActiveModule(){ return !running.isEmpty(); }

    public void init() {
        for (IModule m : running) {
            try {
                m.init();
            } catch (Exception e) {
                logger.error(e);
            }
        }
        NotifyChanged();
    }

    public void destroy() {
        for (IModule m : running) {
            try { m.destroy(); }
            catch (Exception e){ logger.error(e); }
        }
    }

    /**
     * Switches a module on or off. The entry stays in the registry; only the
     * module runtime is created or destroyed.
     */
    public void SetModuleEnabled(IModule m, boolean enabled) {
        if (m == null) return;

        PreferencesHelper.setIsActiveModule(m.GetModuleID(), enabled);

        if (enabled) {
            if (!running.contains(m)) {
                running.add(m);
                logger.info("module " + m.GetShortName() + " enabled");
                try { m.init(); } catch (Exception e) { logger.error(e); }
            }
        } else {
            if (running.remove(m)) {
                logger.info("module " + m.GetShortName() + " disabled");
                try { m.destroy(); } catch (Exception e) { logger.error(e); }
            }
        }
        NotifyChanged();
    }
}
