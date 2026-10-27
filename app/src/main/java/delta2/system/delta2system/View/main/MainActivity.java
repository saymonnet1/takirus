package delta2.system.delta2system.View.main;

import androidx.appcompat.app.AppCompatActivity;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ListView;
import android.widget.Toast;

import delta2.system.delta2system.INotifyChanged;
import delta2.system.delta2system.MainService;
import delta2.system.delta2system.ModuleManager;
import delta2.system.delta2system.R;
import delta2.system.delta2system.View.StarterApp;

public class MainActivity extends AppCompatActivity implements INotifyChanged {

    /**
     * The window can be opened from the launcher or from the notification while
     * the service is still starting, so moduleManager may not be published yet.
     * Wait for it briefly instead of finishing immediately.
     */
    private static final long BIND_RETRY_MS = 200L;
    private static final int BIND_RETRY_LIMIT = 25; // ~5 s

    private static ModuleManager moduleManager;
    ListView modulesList;
    ModuleAdapter adapter;

    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private int bindAttempts;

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
    }

    @Override
    public void OnNotifyChanged() {
        if (modulesList == null) return;
        runOnUiThread(new Runnable() {
            public void run() { modulesList.invalidateViews(); }
        });
    }

    public void OnExitClick(View v){
        MainService.stopApp();
        finish();
    }

    public void OnSettingsClick(View v){
        StarterApp.StartSettings(this);
        finish();
    }
}
