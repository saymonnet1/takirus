package delta2.system.delta2system.View.main;

import androidx.appcompat.app.AppCompatActivity;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import delta2.system.delta2system.INotifyChanged;
import delta2.system.delta2system.MainService;
import delta2.system.delta2system.ModuleManager;
import delta2.system.delta2system.R;
import delta2.system.delta2system.View.StarterApp;
import delta2.system.delta2system.View.settings.GlobalSettings;
import delta2.system.wmotiondetector.motiondetector.Mediator.MediatorMD;

public class MainActivity extends AppCompatActivity implements INotifyChanged {

    /**
     * The window can be opened from the launcher or from the notification while
     * the service is still starting, so moduleManager may not be published yet.
     * Wait for it briefly instead of finishing immediately.
     */
    private static final long BIND_RETRY_MS = 200L;
    private static final int BIND_RETRY_LIMIT = 25; // ~5 s
    /** The status line shows live counters, so refresh it while visible. */
    private static final long STATUS_TICK_MS = 500L;

    private static ModuleManager moduleManager;
    ListView modulesList;
    ModuleAdapter adapter;
    TextView tvState;

    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private int bindAttempts;

    private final Runnable statusTick = new Runnable() {
        @Override public void run() {
            updateState();
            uiHandler.postDelayed(this, STATUS_TICK_MS);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        tryBind();
    }

    @Override
    protected void onResume() {
        super.onResume();
        tryBind();
        uiHandler.removeCallbacks(statusTick);
        uiHandler.post(statusTick);
    }

    @Override
    protected void onPause() {
        uiHandler.removeCallbacks(statusTick);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        uiHandler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    public static void init(ModuleManager m){ moduleManager = m; }

    public static void destroy(){ moduleManager = null; }

    private void tryBind() {
        if (adapter != null) return;

        if (moduleManager != null) {
            connectToAdapter();
            moduleManager.SetNotifyChanged(this);
            return;
        }

        if (bindAttempts++ < BIND_RETRY_LIMIT) {
            uiHandler.postDelayed(new Runnable() {
                @Override public void run() { tryBind(); }
            }, BIND_RETRY_MS);
            return;
        }

        Toast.makeText(this, R.string.service_not_running, Toast.LENGTH_LONG).show();
        finish();
    }

    private void connectToAdapter(){
        adapter = new ModuleAdapter(this, R.layout.list_item, moduleManager.GetModules());
        modulesList = findViewById(R.id.modulsList);
        modulesList.setAdapter(adapter);
        tvState = findViewById(R.id.tvState);
        updateState();
    }

    /**
     * Shows the real detector state instead of a bare action label, so the main
     * screen cannot read as "stopped" while frames are being processed.
     */
    private void updateState() {
        if (tvState == null) return;

        boolean running = moduleManager != null && MediatorMD.IsActive();
        String text = getString(running ? R.string.detector_running : R.string.detector_stopped);
        if (running) {
            String info = MediatorMD.GetInfo();
            if (info != null && !info.isEmpty()) text = text + " · " + info;
        }
        tvState.setText(text);
    }

    @Override
    public void OnNotifyChanged() {
        if (modulesList == null) return;
        // Called from the module-manager timer thread, so touch views only here.
        runOnUiThread(new Runnable() {
            public void run() {
                updateState();
                modulesList.invalidateViews();
            }
        });
    }

    public void OnExitClick(View v){
        MainService.stopApp();
        finish();
    }

    public void OnSettingsClick(View v){
        // The settings screen lists all modules, including the stopped ones, so
        // the detector can be switched back on from there.
        GlobalSettings.init(moduleManager);
        StarterApp.StartSettings(this);
        finish();
    }
}
