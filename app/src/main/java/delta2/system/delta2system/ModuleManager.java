package delta2.system.delta2system;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.Timer;
import java.util.TimerTask;

import delta2.system.common.Helper;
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

    /** All UI work happens on the main thread; the timer only nudges it. */
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private INotifyChanged notifyChanged;
    public void SetNotifyChanged(INotifyChanged n){ notifyChanged = n; }

    private void NotifyChanged(){
        if (notifyChanged != null)
            notifyChanged.OnNotifyChanged();
    }

    public ModuleManager(Context c){
        context = c != null ? c.getApplicationContext() : null;

        // Only the motion detector module is wired in this build.
        modules.add(new delta2.system.wmotiondetector.Module(context));

        for (IModule m : modules) {
            if (PreferencesHelper.getIsActiveModule(m.GetModuleID()))
                running.add(m);
        }
    }

    public ArrayList<IModule> GetAllModules(){ return modules; }

    /** Modules that are switched on; the main screen lists these. */
    public ArrayList<IModule> GetModules(){ return running; }

    public boolean CheckExistsActiveModule(){ return !running.isEmpty(); }

    Timer timer;

    public void init() {
        for (IModule m : running) {
            try {
                m.init();
            } catch (Exception e) {
                logger.error(e);
            }
        }
        initTimerCheckState();
    }

    public void destroy() {
        if (timer != null) {
            timer.cancel();
            timer = null;
        }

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

    private void initTimerCheckState(){
        TimerTask timerTask = new TimerTask() {
            @Override
            public void run() {
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            NotifyChanged();
                        } catch (Exception ex) {
                            Helper.Ex2Log(ex);
                        }
                    }
                });
            }
        };
        timer = new Timer();
        timer.schedule(timerTask, 0, 400);
    }
}
