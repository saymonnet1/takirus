package com.dozor.app.View.settings;

import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.CompoundButton;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.dozor.app.BuildConfig;
import com.dozor.app.ModuleManager;
import com.dozor.app.PreferencesHelper;
import com.dozor.app.R;
import com.dozor.common.Log.L;
import com.dozor.common.interfaces.module.IModule;

/**
 * App settings: startup behaviour, log level and the service modules.
 *
 * The screen is built from cards and switches rather than a module registry, so
 * it reads as settings of one product instead of a plugin list.
 */
public class GlobalSettings extends AppCompatActivity {

    private static final String CODE_DETECTOR = "wmd";
    private static final String CODE_TELEGRAM = "ttm";
    private static final String CODE_TELEPHONY = "tph";

    private static ModuleManager moduleManager;

    private Switch swAutostart;
    private Switch swDetector;
    private Switch swTelegram;
    private Switch swTelephony;
    private Spinner spLogLevel;

    public static void init(ModuleManager m) { moduleManager = m; }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_global_settings);
        L.log.debug("settings open");

        TextView version = findViewById(R.id.tvSettingsVersion);
        version.setText(getString(R.string.settings_version, BuildConfig.VERSION_NAME));

        swAutostart = findViewById(R.id.swAutostart);
        swDetector = findViewById(R.id.swModuleDetector);
        swTelegram = findViewById(R.id.swModuleTelegram);
        swTelephony = findViewById(R.id.swModuleTelephony);
        spLogLevel = findViewById(R.id.spLogLevel);

        initAutostart();
        initLogLevel();
        initModules();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshModules();
    }

    private void initAutostart() {
        swAutostart.setChecked(PreferencesHelper.getAutoStart());
        swAutostart.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                PreferencesHelper.setAutoStart(isChecked);
                // The job is the fallback for skins that swallow BOOT_COMPLETED.
                if (isChecked) com.dozor.app.AutostartJobService.schedule(buttonView.getContext());
                else com.dozor.app.AutostartJobService.cancel(buttonView.getContext());
            }
        });
    }

    private void initLogLevel() {
        final ArrayAdapter<CharSequence> levels = ArrayAdapter.createFromResource(this,
                R.array.log_level_array, android.R.layout.simple_spinner_item);
        levels.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);

        spLogLevel.setAdapter(levels);
        spLogLevel.setSelection(Math.max(0, levels.getPosition(PreferencesHelper.getLogLevel())));

        spLogLevel.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                String level = levels.getItem(position).toString();
                PreferencesHelper.setLogLevel(level);
                try { L.setLogLevel(level); } catch (Exception ignored) { }
            }

            @Override public void onNothingSelected(AdapterView<?> parent) { }
        });
    }

    private void initModules() {
        bindModule(swDetector, CODE_DETECTOR);
        bindModule(swTelegram, CODE_TELEGRAM);
        bindModule(swTelephony, CODE_TELEPHONY);
        refreshModules();
    }

    private void bindModule(final Switch view, final String code) {
        if (view == null) return;
        view.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                IModule module = findModule(code);
                if (module != null && moduleManager != null) {
                    moduleManager.SetModuleEnabled(module, isChecked);
                }
            }
        });
    }

    private IModule findModule(String code) {
        if (moduleManager == null) return null;
        for (IModule module : moduleManager.GetAllModules()) {
            if (code.equals(module.GetShortName())) return module;
        }
        return null;
    }

    /** States are refreshed without firing the listeners (they would re-toggle). */
    private void refreshModules() {
        setCheckedSilently(swDetector, CODE_DETECTOR);
        setCheckedSilently(swTelegram, CODE_TELEGRAM);
        setCheckedSilently(swTelephony, CODE_TELEPHONY);
    }

    private void setCheckedSilently(Switch view, String code) {
        if (view == null) return;
        IModule module = findModule(code);
        if (module == null) return;

        boolean enabled = PreferencesHelper.getIsActiveModule(module.GetModuleID());
        if (view.isChecked() == enabled) return;

        view.setOnCheckedChangeListener(null);
        view.setChecked(enabled);
        bindModule(view, code);
    }

    /** System dialog that asks to exclude the app from battery optimizations. */
    public void onBatteryOptimizationClick(View v) {
        try {
            android.content.Intent intent = new android.content.Intent(
                    android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
            intent.setData(android.net.Uri.parse("package:" + getPackageName()));
            startActivity(intent);
        } catch (Exception e) {
            startSystemSettings();
        }
    }

    /** The system list where the app can be marked as not optimised. */
    public void onBatterySettingsClick(View v) {
        com.dozor.app.VendorAutostart.openBatterySettings(this);
    }

    /** ColorOS/MIUI/EMUI keep their auto-start switches in their own screens. */
    public void onVendorAutostartClick(View v) {
        if (com.dozor.app.VendorAutostart.open(this)) return;
        android.widget.Toast.makeText(this, R.string.settings_autostart_vendor_fail,
                android.widget.Toast.LENGTH_LONG).show();
    }

    /** App details, where vendor skins keep their own background switches. */
    public void onSystemSettingsClick(View v) {
        startSystemSettings();
    }

    private void startSystemSettings() {
        try {
            android.content.Intent intent = new android.content.Intent(
                    android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            intent.setData(android.net.Uri.parse("package:" + getPackageName()));
            startActivity(intent);
        } catch (Exception ignored) { }
    }

    public void onAboutClick(View v) {
        startActivity(new android.content.Intent(this, com.dozor.app.View.AboutActivity.class));
    }

    public void onCloseClick(View v) {
        finish();
    }
}
