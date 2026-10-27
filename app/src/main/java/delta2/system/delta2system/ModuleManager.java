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
import delta2.system.wmotiondetector.motiondetector.Mediator.ICommandExcecuted;
import delta2.system.wmotiondetector.motiondetector.Mediator.MediatorMD;


public class ModuleManager implements ICommandExcecuted {

    private final Context context;

    protected ILogger logger = Log.Instance();

    private final ArrayList<IModule> modulesAll = new ArrayList<>();
    private final ArrayList<IModule> activeModules = new ArrayList<>();

    /**
     * Module lifecycle is reconciled on the main thread: the adapter iterates
     * the active list on the UI thread, so mutating it from the timer thread
     * would race.
     */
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
        modulesAll.add(new delta2.system.wmotiondetector.Module(context));

        for (IModule m : modulesAll) {
            if (PreferencesHelper.getIsActiveModule(m.GetModuleID()))
                activeModules.add(m);
        }

        MediatorMD.SetActive(!activeModules.isEmpty());
        MediatorMD.registerCommandExcecuted(this);
    }

    public ArrayList<IModule> GetAllModules(){ return modulesAll; }

    public boolean CheckExistsActiveModule(){ return !activeModules.isEmpty(); }

    public ArrayList<IModule> GetModules(){ return activeModules; }

    public boolean IsModuleActive(IModule m){ return m != null && activeModules.contains(m); }

    Timer timer;

    private void initModules() {
        for (IModule m : activeModules) {
            try {
                m.init();
            } catch (Exception e) {
                logger.error(e);
            }
        }
    }

    public void init() {
        initModules();
        initTimerCheckState();
    }

    public void destroy() {
        try { MediatorMD.unregisterCommandExcecuted(this); } catch (Exception ignored) { }

        if (timer != null) {
            timer.cancel();
            timer = null;
        }

        for (IModule m : activeModules) {
            try { m.destroy(); }
            catch (Exception e){ logger.error(e); }
        }
    }

    /**
     * Starts or stops a module for real, not just the preference: the camera has
     * to be released when the detector is switched off, otherwise the LED stays
     * on and the battery drains while the UI claims the detector is stopped.
     */
    private void applyModuleState(IModule m, boolean active) {
        if (active) {
            if (!activeModules.contains(m)) {
                activeModules.add(m);
                logger.info("module " + m.GetShortName() + " started");
                try { m.init(); } catch (Exception e) { logger.error(e); }
            }
        } else {
            if (activeModules.remove(m)) {
                logger.info("module " + m.GetShortName() + " stopped");
                try { m.destroy(); } catch (Exception e) { logger.error(e); }
            }
        }
    }

    /** Preference is the source of truth; the running modules follow it. */
    private void reconcileModules() {
        for (IModule m : modulesAll) {
            boolean want = PreferencesHelper.getIsActiveModule(m.GetModuleID());
            if (want != activeModules.contains(m))
                applyModuleState(m, want);
        }
    }

    /** The settings screen asks to flip the detector; the preference stays the truth. */
    @Override
    public void OnCommandExcecuted(String cmd) {
        if (!"toggle-active".equals(cmd) || modulesAll.isEmpty()) return;

        IModule m = modulesAll.get(0);
        boolean active = !PreferencesHelper.getIsActiveModule(m.GetModuleID());
        PreferencesHelper.setIsActiveModule(m.GetModuleID(), active);
        applyModuleState(m, active);
        MediatorMD.SetActive(active);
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
                            reconcileModules();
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
