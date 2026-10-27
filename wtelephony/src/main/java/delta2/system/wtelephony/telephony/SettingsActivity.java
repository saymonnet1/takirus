package delta2.system.wtelephony.telephony;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import delta2.system.common.proxy.ProxySettings;
import delta2.system.wtelephony.R;
import delta2.system.wtelephony.telephony.preferences.PreferencesHelper;

/**
 * Settings of the telephony module: the number commands are accepted from, SMS
 * forwarding, and the current proxy state. SMS permissions are requested here,
 * because the module only becomes useful after the user opens this screen.
 */
public class SettingsActivity extends AppCompatActivity {

    private static final int REQUEST_SMS = 4201;

    private EditText etPhone;
    private CheckBox cbForward;
    private TextView tvProxy;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        PreferencesHelper.Init(this);
        ProxySettings.init(this);

        etPhone = findViewById(R.id.etPhone);
        cbForward = findViewById(R.id.cbForward);
        tvProxy = findViewById(R.id.tvProxy);

        etPhone.setText(PreferencesHelper.getPhoneNum());
        cbForward.setChecked(PreferencesHelper.getForwardSms());

        requestSmsPermissions();
    }

    @Override
    protected void onResume() {
        super.onResume();
        tvProxy.setText(getString(R.string.tph_proxy_state, ProxySettings.describe()));
    }

    private void requestSmsPermissions() {
        String[] needed = new String[]{
                Manifest.permission.RECEIVE_SMS,
                Manifest.permission.SEND_SMS,
                Manifest.permission.READ_SMS
        };

        boolean allGranted = true;
        for (String permission : needed) {
            if (ContextCompat.checkSelfPermission(this, permission)
                    != PackageManager.PERMISSION_GRANTED) {
                allGranted = false;
                break;
            }
        }
        if (!allGranted) {
            ActivityCompat.requestPermissions(this, needed, REQUEST_SMS);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_SMS) {
            Toast.makeText(this, R.string.tph_need_sms_permission, Toast.LENGTH_LONG).show();
        }
    }

    public void onCloseClick(View view) {
        PreferencesHelper.setPhoneNum(etPhone.getText().toString().trim());
        PreferencesHelper.setForwardSms(cbForward.isChecked());
        // The module reads the number on every SMS, so a restart is not required.
        finish();
    }
}
