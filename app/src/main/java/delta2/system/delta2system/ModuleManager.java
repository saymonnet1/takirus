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
 * Modules are created and initialised once, when the service starts, and live
 * until it stops. They are never switched off from the UI: a module keeps its
 * settings (camera, size, rotation, delta) and must stay controllable even
 * while its work is paused — a transport module will later drive it remotely
 * regardless of the running state.
 *
 * Turning detection on and off is a runtime flag inside the module, not a
 * lifecycle operation.
 */
public class ModuleManager {

    private final Context context;

    protected ILogger logger = Log.Instance();

    private final ArrayList<IModule> modules = new ArrayList<>();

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
    }

    public ArrayList<IModule> GetAllModules(){ return modules; }

    /** The module list is the module registry: modules are always present. */
    public ArrayList<IModule> GetModules(){ return modules; }

    public boolean CheckExistsActiveModule(){ return !modules.isEmpty(); }

    Timer timer;

    public void init() {
        for (IModule m : modules) {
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

        for (IModule m : modules) {
            try { m.destroy(); }
            catch (Exception e){ logger.error(e); }
        }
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
