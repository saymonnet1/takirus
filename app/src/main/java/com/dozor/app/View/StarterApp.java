package com.dozor.app.View;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.widget.Toast;

import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import java.util.ArrayList;

import com.dozor.common.Helper;
import com.dozor.app.MainService;
import com.dozor.app.PreferencesHelper;
import com.dozor.app.R;
import com.dozor.app.View.main.MainActivity;
import com.dozor.app.View.settings.GlobalSettings;
import com.dozor.app.View.onboarding.OnboardingActivity;

public class StarterApp extends Activity {

    public final static String _SHOW_SETTINGS = "_SHOW_SETTINGS";
    private static final int REQ_PERMS = 100;

    public static void StartApp(Context c) {
        Intent i = new Intent(c, StarterApp.class);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        c.startActivity(i);
    }

    public static void StartSettings(Context c) {
        Intent i = new Intent(c, StarterApp.class);
        i.putExtra(_SHOW_SETTINGS, true);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        c.startActivity(i);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_starter_app);

        Helper.setWorkDir(this.getFilesDir());

        if (!PreferencesHelper.isOnboardingAccepted()) {
            startActivity(new Intent(this, OnboardingActivity.class));
            finish();
            return;
        }

        if (getIntent().getBooleanExtra(_SHOW_SETTINGS, false)) {
            startActivity(new Intent(this, GlobalSettings.class));
            finish();
            return;
        }

        if (hasRequiredPermissions()) {
            startMainService();
            finish();
        } else {
            requestRuntimePermissions();
        }
    }

    private boolean hasCameraPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED;
    }

    private boolean hasRequiredPermissions() {
        if (!hasCameraPermission()) return false;
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    != PackageManager.PERMISSION_GRANTED) return false;
        }
        return true;
    }

    private void requestRuntimePermissions() {
        ArrayList<String> need = new ArrayList<>();
        need.add(Manifest.permission.CAMERA);

        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
            // From API 29 photos go through MediaStore, which needs no storage
            // permission at all; older devices write the public album directly.
            need.add(Manifest.permission.WRITE_EXTERNAL_STORAGE);
        }

        if (Build.VERSION.SDK_INT >= 33)
            need.add("android.permission.POST_NOTIFICATIONS");

        ActivityCompat.requestPermissions(this, need.toArray(new String[0]), REQ_PERMS);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQ_PERMS) return;

        if (hasCameraPermission()) {
            startMainService();
        } else {
            Toast.makeText(this, R.string.camera_permission_required, Toast.LENGTH_LONG).show();
        }
        finish();
    }

    private void startMainService() {
        Intent svc = new Intent(this, MainService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(svc);
        else startService(svc);

        // This is a foreground activity, so opening the window is allowed here.
        // The service must not start activities on its own (Android 10+).
        startActivity(new Intent(this, MainActivity.class));
    }
}

