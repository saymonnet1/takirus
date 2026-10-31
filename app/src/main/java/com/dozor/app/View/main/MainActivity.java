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
    private static final String CODE_HARDWARE = "whi";

    private static ModuleManager moduleManager;

    private TextView tvDetectorState;
    private TextView tvDetectorDetails;
    private TextView tvTelegram;
    private TextView tvTgProxy;
    private TextView tvTgServer;
    private Boolean tgServerOk;
    private boolean tgChecking;
    private TextView tvDeviceCpu;
    private TextView tvDeviceRam;
    private TextView tvDeviceStorage;
    private boolean deviceRefreshRunning;
    private long tgServerCheckedAt;
    private Button btDetector;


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

        tvTgProxy = findViewById(R.id.tvTgProxy);
        tvTgServer = findViewById(R.id.tvTgServer);
        tvDeviceCpu = findViewById(R.id.tvDeviceCpu);
        tvDeviceRam = findViewById(R.id.tvDeviceRam);
        tvDeviceStorage = findViewById(R.id.tvDeviceStorage);
        refreshDeviceLoad();

        findViewById(R.id.btTgCheck).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { checkTelegramServer(null); }
        });

        findViewById(R.id.btTgProxy).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new android.content.Intent(MainActivity.this,
                        com.dozor.ttelegram.transporttelegram.SettingsActivity.class));
            }
        });

        btDetector.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { toggleDetector(); }
        });

        findViewById(R.id.btDetectorSettings).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openDetectorSettings(); }
        });

        findViewById(R.id.btTelegram).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openTelegramLogin(); }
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

    /**
     * Fills the device card. Reading the processor load needs a short pair of
     * samples, so the work happens off the UI thread and only the labels are
     * updated from here.
     */
    private void refreshDeviceLoad() {
        if (deviceRefreshRunning || tvDeviceCpu == null) return;
        deviceRefreshRunning = true;

        final android.content.Context app = getApplicationContext();
        new Thread(new Runnable() {
            @Override public void run() {
                final String cpu = com.dozor.whardwareinfo.hardwareinfo.hardware.DeviceUsage.cpu();
                final String ram = com.dozor.whardwareinfo.hardwareinfo.hardware.DeviceUsage.ram(app);
                final String storage = com.dozor.whardwareinfo.hardwareinfo.hardware.DeviceUsage.storage();

                uiHandler.post(new Runnable() {
                    @Override public void run() {
                        deviceRefreshRunning = false;
                        if (isFinishing()) return;
                        if (tvDeviceCpu != null) tvDeviceCpu.setText(cpu);
                        if (tvDeviceRam != null) tvDeviceRam.setText(ram);
                        if (tvDeviceStorage != null) tvDeviceStorage.setText(storage);
                        uiHandler.postDelayed(new Runnable() {
                            @Override public void run() { refreshDeviceLoad(); }
                        }, 8000L);
                    }
                });
            }
        }, "device-load").start();
    }

    /** Checks the route to Telegram and remembers the result for the login button. */
    private void checkTelegramServer(final android.content.DialogInterface.OnClickListener afterFail) {
        final com.dozor.ttelegram.transporttelegram.transport.TelegramTransport transport =
                com.dozor.ttelegram.transporttelegram.LoginActivity.GetTransport();
        if (tvTgServer == null) return;

        tvTgServer.setText(R.string.ttm_server_checking);
        tvTgServer.setTextColor(0xFFCCCCCC);
        tgChecking = true;
        if (transport == null) {
            tvTgServer.setText(R.string.ttm_connect_not_ready);
            return;
        }

        transport.checkTelegramReachable(new com.dozor.ttelegram.transporttelegram.transport.TelegramTransport.ProxyTestCallback() {
            @Override public void onResult(final boolean ok, final String info) {
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        tgServerOk = ok;
                        tgChecking = false;
                        tgServerCheckedAt = System.currentTimeMillis();
                        if (tvTgServer == null) return;
                        tvTgServer.setText(ok
                                ? getString(R.string.ttm_server_ok, info)
                                : getString(R.string.ttm_unreachable_message));
                        tvTgServer.setTextColor(ok ? 0xFF00BFA5 : 0xFFE53935);
                        if (!ok && afterFail != null) showUnreachableDialog(afterFail);
                    }
                });
            }
        });
    }

    private void showUnreachableDialog(final android.content.DialogInterface.OnClickListener retry) {
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(R.string.ttm_unreachable_title)
                .setMessage(R.string.ttm_unreachable_message)
                .setPositiveButton(R.string.ttm_configure_proxy,
                        new android.content.DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(android.content.DialogInterface dialog, int which) {
                                startActivity(new android.content.Intent(MainActivity.this,
                                        com.dozor.ttelegram.transporttelegram.SettingsActivity.class));
                            }
                        })
                .setNeutralButton(R.string.ttm_continue_anyway, retry)
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    /** Login button: check the route first, then open the token screen. */
    private void openTelegramLogin() {
        final com.dozor.ttelegram.transporttelegram.transport.TelegramTransport transport =
                com.dozor.ttelegram.transporttelegram.LoginActivity.GetTransport();
        if (transport == null) {
            Toast.makeText(this, R.string.ttm_connect_not_ready, Toast.LENGTH_LONG).show();
            return;
        }

        final Runnable open = new Runnable() {
            @Override public void run() { transport.requestBotTokenLogin(); }
        };

        boolean fresh = tgServerOk != null && System.currentTimeMillis() - tgServerCheckedAt < 60_000L;
        if (fresh && tgServerOk) {
            open.run();
        } else if (fresh) {
            showUnreachableDialog(new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface dialog, int which) { open.run(); }
            });
        } else {
            checkTelegramServer(new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface dialog, int which) { open.run(); }
            });
        }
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

        if (tvTgProxy != null) {
            tvTgProxy.setText(getString(R.string.dashboard_proxy_line,
                    com.dozor.common.proxy.ProxySettings.describe()));
        }

        // First refresh after binding: probe the server once, so the card is not
        // stuck on "checking".
        if (!tgChecking && tgServerOk == null) {
            checkTelegramServer(null);
        }

        android.view.View login = findViewById(R.id.btTelegram);
        if (login != null) {
            login.setVisibility(authorized ? android.view.View.GONE : android.view.View.VISIBLE);
            if (login instanceof android.widget.Button) {
                ((android.widget.Button) login).setText(R.string.dashboard_telegram_login_token);
            }
        }

        if (!telegramOn) tvTelegram.setText(R.string.dashboard_telegram_off);
        else if (revoked) tvTelegram.setText(R.string.dashboard_telegram_revoked);
        else if (!authorized) tvTelegram.setText(R.string.dashboard_telegram_off);
        else if (paired) tvTelegram.setText(R.string.dashboard_telegram_paired);
        else tvTelegram.setText(R.string.dashboard_telegram_enabled);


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
