package com.dozor.app;

import android.content.Context;

import java.util.ArrayList;

import com.dozor.common.interfaces.module.IModule;
import com.dozor.framework.common.Log;
import com.dozor.framework.interfaces.ILogger;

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

        modules.add(new com.dozor.wmotiondetector.Module(context));
        modules.add(new com.dozor.ttelegram.Module(context));
        modules.add(new com.dozor.whardwareinfo.Module(context));
        modules.add(new com.dozor.wtelephony.Module(context));

        // Fresh installs start with the detector and Telegram switched on and
        // telephony off: detection is stopped, but the module answers commands,
        // so /start in the chat works right away.
        if (!PreferencesHelper.isModuleDefaultsApplied()) {
            for (IModule m : modules) {
                String code = m.GetShortName();
                boolean on = "wmd".equals(code) || "ttm".equals(code) || "whi".equals(code);
                PreferencesHelper.setIsActiveModule(m.GetModuleID(), on);
            }
            PreferencesHelper.setModuleDefaultsApplied();
        }

        // Existing installs already applied the old "everything off" default, so
        // the detector is switched on once here instead of silently staying dead.
        if (!PreferencesHelper.isDetectorDefaultApplied()) {
            for (IModule m : modules) {
                if ("wmd".equals(m.GetShortName())) {
                    PreferencesHelper.setIsActiveModule(m.GetModuleID(), true);
                }
            }
            PreferencesHelper.setDetectorDefaultApplied();
        }

        for (IModule m : modules) {
            // Every enabled module starts, transports included: they are still
            // opt-in (the default is off), but once the user has switched one on
            // it must come back after a restart, otherwise Telegram stops working
            // while the dashboard claims it is connected.
            if (PreferencesHelper.getIsActiveModule(m.GetModuleID())) {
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
