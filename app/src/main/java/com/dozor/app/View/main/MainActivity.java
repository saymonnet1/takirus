package com.dozor.app.View.main;

import androidx.appcompat.app.AppCompatActivity;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import com.dozor.app.INotifyChanged;
import com.dozor.app.MainService;
import com.dozor.app.ModuleManager;
import com.dozor.app.PreferencesHelper;
import com.dozor.app.R;
import com.dozor.app.VendorAutostart;
import com.dozor.app.View.StarterApp;
import com.dozor.app.View.settings.GlobalSettings;
import com.dozor.common.interfaces.module.IModule;
import com.dozor.wmotiondetector.motiondetector.Detector.CamearaProps;
import com.dozor.wmotiondetector.motiondetector.Mediator.MediatorMD;

/**
 * Single dashboard: detector state and the start/stop button, the Telegram
 * connection, and the optional features. Modules still exist underneath, but the
 * user sees a device, not a registry of plugins.
 */
public class MainActivity extends AppCompatActivity implements INotifyChanged {

    private static final long BIND_RETRY_MS = 200L;
    private static final int BIND_RETRY_LIMIT = 25; // ~5 s
    private static final long STATUS_TICK_MS = 500L;

    private static final String CODE_DETECTOR = "wmd";
    private static final String CODE_TELEGRAM = "ttm";
    private static final String CODE_TELEPHONY = "tph";
    private static final String CODE_HARDWARE = "whi";

    private static ModuleManager moduleManager;

    private TextView tvDetectorState;
    private TextView tvDetectorDetails;
    private TextView tvTelegram;
    private Button btDetector;
    private Switch swTelephony;


    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private int bindAttempts;
    private boolean binding;

    private final Runnable statusTick = new Runnable() {
        @Override public void run() {
            updateDashboard();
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
        askBatteryOptimization();
        askVendorAutostart();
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

    public static void init(ModuleManager m) { moduleManager = m; }

    public static void destroy() { moduleManager = null; }

    private void tryBind() {
        if (binding) return;

        if (moduleManager != null) {
            binding = true;
            connect();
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

    /**
     * Battery optimization is what keeps the detector from coming back after a
     * reboot on vendor skins. Ask once, right on the dashboard.
     */
    private void askBatteryOptimization() {
        if (PreferencesHelper.isBatteryOptAsked()) return;
        if (!PreferencesHelper.getAutoStart()) return;

        try {
            android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
            if (pm == null || pm.isIgnoringBatteryOptimizations(getPackageName())) return;
        } catch (Exception e) {
            return;
        }

        PreferencesHelper.setBatteryOptAsked();
        try {
            android.content.Intent intent = new android.content.Intent(
                    android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
            intent.setData(android.net.Uri.parse("package:" + getPackageName()));
            startActivity(intent);
        } catch (Exception ignored) { }
    }

    /**
     * Vendor skins ship auto-start switched off. Android offers no API to read or
     * change it, so the app asks once and opens the right screen.
     */
    private void askVendorAutostart() {
        if (PreferencesHelper.isVendorAutostartAsked()) return;
        if (!PreferencesHelper.getAutoStart()) return;
        if (!VendorAutostart.isIgnoringBatteryOptimizations(this)) return;

        PreferencesHelper.setVendorAutostartAsked();
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(R.string.settings_autostart_vendor)
                .setMessage(R.string.settings_autostart_vendor_hint)
                .setPositiveButton(R.string.settings_autostart_vendor,
                        new android.content.DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(android.content.DialogInterface dialog, int which) {
                                VendorAutostart.open(MainActivity.this);
                            }
                        })
                .setNegativeButton(R.string.exit_confirm_cancel, null)
                .show();
    }

    private void connect() {
        tvDetectorState = findViewById(R.id.tvDetectorState);
        tvDetectorDetails = findViewById(R.id.tvDetectorDetails);
        tvTelegram = findViewById(R.id.tvTelegram);
        btDetector = findViewById(R.id.btDetector);

        android.widget.TextView version = findViewById(R.id.tvVersion);
        if (version != null) version.setText(com.dozor.app.BuildConfig.VERSION_NAME);
        swTelephony = findViewById(R.id.swTelephony);
        findViewById(R.id.btTelephonySettings).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openFeatureSettings(CODE_TELEPHONY, "tph"); }
        });

        btDetector.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { toggleDetector(); }
        });

        findViewById(R.id.btDetectorSettings).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openDetectorSettings(); }
        });

        findViewById(R.id.btTelegram).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openTelegram(); }
        });

        findViewById(R.id.rowTelephony).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openFeatureSettings(CODE_TELEPHONY, "tph"); }
        });


        swTelephony.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton button, boolean checked) {
                setModuleEnabled(CODE_TELEPHONY, checked);
            }
        });


        updateDashboard();
    }

    private IModule findModule(String code) {
        if (moduleManager == null) return null;
        for (IModule m : moduleManager.GetAllModules()) {
            if (code.equals(m.GetShortName())) return m;
        }
        return null;
    }

    private boolean isModuleOn(String code) {
        IModule m = findModule(code);
        return m != null && PreferencesHelper.getIsActiveModule(m.GetModuleID());
    }

    private void setModuleEnabled(String code, boolean enabled) {
        IModule m = findModule(code);
        if (m != null && moduleManager != null) moduleManager.SetModuleEnabled(m, enabled);
        updateDashboard();
    }

    private void toggleDetector() {
        IModule detector = findModule(CODE_DETECTOR);
        if (detector == null) return;

        if (!PreferencesHelper.getIsActiveModule(detector.GetModuleID())) {
            // Detection needs the module itself to be on.
            moduleManager.SetModuleEnabled(detector, true);
        }

        boolean active = MediatorMD.IsActive();
        com.dozor.wmotiondetector.motiondetector.Preferences.PreferencesHelper.SetIsActive(!active);
        updateDashboard();
    }

    /** A tap on a feature row opens that module's own settings screen. */
    private void openFeatureSettings(String code, String tag) {
        IModule module = findModule(code);
        if (module == null) {
            Toast.makeText(this, "Module " + tag + " is not available", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!PreferencesHelper.getIsActiveModule(module.GetModuleID())) {
            moduleManager.SetModuleEnabled(module, true);
        }
        module.OpenSettings();
    }

    private void openDetectorSettings() {
        IModule detector = findModule(CODE_DETECTOR);
        if (detector == null) return;

        if (!PreferencesHelper.getIsActiveModule(detector.GetModuleID())) {
            // The settings screen needs the module alive to preview the camera.
            moduleManager.SetModuleEnabled(detector, true);
        }
        detector.OpenSettings();
    }

    private void openTelegram() {
        IModule telegram = findModule(CODE_TELEGRAM);
        if (telegram == null) return;

        if (!PreferencesHelper.getIsActiveModule(telegram.GetModuleID())) {
            moduleManager.SetModuleEnabled(telegram, true);
        }
        startActivity(new android.content.Intent(this,
                com.dozor.ttelegram.transporttelegram.ConnectActivity.class));
    }

    /** Refreshes every card; called on resume, on module events and on a 0.5 s tick. */
    private void updateDashboard() {
        if (tvDetectorState == null) return;

        boolean active = MediatorMD.IsActive();
        tvDetectorState.setText(active ? R.string.dashboard_detector_on : R.string.dashboard_detector_off);
        btDetector.setText(active ? R.string.dashboard_stop : R.string.dashboard_start);
        tvDetectorDetails.setText(detectorDetails());

        boolean telegramOn = isModuleOn(CODE_TELEGRAM);
        boolean authorized = false;
        try {
            com.dozor.ttelegram.transporttelegram.transport.TelegramTransport transport =
                    com.dozor.ttelegram.transporttelegram.LoginActivity.GetTransport();
            authorized = transport != null && transport.isAuthorized();
        } catch (Throwable ignored) { }

        // A chat bound by a logged-out session is not a working chat.
        boolean paired = authorized && com.dozor.ttelegram.transporttelegram.preferences.PreferencesHelper.existsChatId();
        boolean revoked = false;
        try {
            com.dozor.ttelegram.transporttelegram.transport.TelegramTransport t2 =
                    com.dozor.ttelegram.transporttelegram.LoginActivity.GetTransport();
            revoked = t2 != null && t2.isSessionRevoked();
        } catch (Throwable ignored) { }

        if (!telegramOn) tvTelegram.setText(R.string.dashboard_telegram_off);
        else if (revoked) tvTelegram.setText(R.string.dashboard_telegram_revoked);
        else if (!authorized) tvTelegram.setText(R.string.dashboard_telegram_off);
        else if (paired) tvTelegram.setText(R.string.dashboard_telegram_paired);
        else tvTelegram.setText(R.string.dashboard_telegram_enabled);

        boolean telephony = isModuleOn(CODE_TELEPHONY);
        if (swTelephony.isChecked() != telephony) swTelephony.setChecked(telephony);

        // Hardware info has no switch any more: it is always on.
        if (!isModuleOn(CODE_HARDWARE)) setModuleEnabled(CODE_HARDWARE, true);
    }

    private String detectorDetails() {
        String camera = "—";
        try {
            // CameraPropHelper works without an open camera, while the mediator only
            // knows the answer once the detector module has started.
            CamearaProps props = com.dozor.wmotiondetector.motiondetector.Detector
                    .CameraPropHelper.getPropsCamera();
            if (props != null && props.values != null && !props.values.isEmpty()) {
                int current = Math.max(0, Math.min(props.current, props.values.size() - 1));
                camera = props.values.get(current);
            }
        } catch (Exception ignored) { }
        return getString(R.string.dashboard_camera, camera);
    }

    @Override
    public void OnNotifyChanged() {
        runOnUiThread(new Runnable() {
            public void run() { updateDashboard(); }
        });
    }

    public void OnExitClick(View v) {
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(R.string.exit_confirm_title)
                .setMessage(R.string.exit_confirm_message)
                .setNegativeButton(R.string.exit_confirm_cancel, null)
                .setPositiveButton(R.string.exit_confirm_ok, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        MainService.stopApp();
                        finishAffinity();
                    }
                })
                .show();
    }

    public void OnSettingsClick(View v) {
        GlobalSettings.init(moduleManager);
        // Plain start: settings sit on top of the dashboard, so closing them
        // returns here instead of leaving the app with no activity at all.
        startActivity(new android.content.Intent(this, GlobalSettings.class));
    }
}
