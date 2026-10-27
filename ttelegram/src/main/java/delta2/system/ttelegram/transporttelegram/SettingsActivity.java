package delta2.system.ttelegram.transporttelegram;

import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import delta2.system.ttelegram.R;
import delta2.system.common.proxy.ProxySettings;
import delta2.system.ttelegram.transporttelegram.preferences.PreferencesHelper;
import delta2.system.ttelegram.transporttelegram.transport.TelegramTransport;


public class SettingsActivity extends AppCompatActivity {


    CheckBox cbText;
    CheckBox cbPhoto;
    CheckBox cbFile;
    CheckBox cbLocation;
    CheckBox cbNotifyOnline;
    Button btClose;
    Button btProxyTest;
    CheckBox cbProxyEnabled;
    RadioGroup rgProxyType;
    RadioButton rbMtproto;
    RadioButton rbSocks5;
    EditText etProxyHost;
    EditText etProxyPort;
    EditText etProxySecret;
    EditText etProxyUser;
    EditText etProxyPass;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ProxySettings.init(this);
        setContentView(R.layout.activity_telegram_settings);

        cbText  = findViewById(R.id.cbText);
        cbFile  = findViewById(R.id.cbFile);
        cbPhoto = findViewById(R.id.cbPhoto);
        cbLocation = findViewById(R.id.cbLocation);
        btClose = findViewById(R.id.btClose);
        cbNotifyOnline = findViewById(R.id.cbNotifyOnline);

        cbProxyEnabled = findViewById(R.id.cbProxyEnabled);
        rgProxyType = findViewById(R.id.rgProxyType);
        rbMtproto = findViewById(R.id.rbMtproto);
        rbSocks5 = findViewById(R.id.rbSocks5);
        etProxyHost = findViewById(R.id.etProxyHost);
        etProxyPort = findViewById(R.id.etProxyPort);
        etProxySecret = findViewById(R.id.etProxySecret);
        etProxyUser = findViewById(R.id.etProxyUser);
        etProxyPass = findViewById(R.id.etProxyPass);
        btProxyTest = findViewById(R.id.btProxyTest);

        init();
    }

    private void init(){
        cbText.setChecked(PreferencesHelper.getSendText());
        cbFile.setChecked(PreferencesHelper.getSendFile());
        cbPhoto.setChecked(PreferencesHelper.getSendPhoto());
        cbLocation.setChecked(PreferencesHelper.getSendLocation());
        cbNotifyOnline.setChecked(PreferencesHelper.GetNotifyOnline());

        cbProxyEnabled.setChecked(PreferencesHelper.getProxyEnabled());
        boolean socks = "socks5".equalsIgnoreCase(PreferencesHelper.getProxyType());
        rbSocks5.setChecked(socks);
        rbMtproto.setChecked(!socks);
        etProxyHost.setText(PreferencesHelper.getProxyHost());
        etProxyPort.setText(String.valueOf(PreferencesHelper.getProxyPort()));
        etProxySecret.setText(PreferencesHelper.getProxySecret());
        etProxyUser.setText(PreferencesHelper.getProxyUser());
        etProxyPass.setText(PreferencesHelper.getProxyPass());
        updateProxyVisibility();
    }

    public void onClick(View view) {
        if (view.equals(cbText))
            PreferencesHelper.setSendText(cbText.isChecked());
        else if (view.equals(cbFile))
            PreferencesHelper.setSendFile(cbFile.isChecked());
        else if (view.equals(cbPhoto))
            PreferencesHelper.setSendPhoto(cbPhoto.isChecked());
        else if (view.equals(cbLocation))
            PreferencesHelper.setSendLocation(cbLocation.isChecked());
        else if (view.equals(cbNotifyOnline))
            PreferencesHelper.SetNotifyOnline(cbNotifyOnline.isChecked());
    }

    /** MTProto needs the secret, SOCKS5 needs credentials; show only the relevant fields. */
    private void updateProxyVisibility() {
        boolean socks = rbSocks5.isChecked();
        etProxySecret.setVisibility(socks ? View.GONE : View.VISIBLE);
        etProxyUser.setVisibility(socks ? View.VISIBLE : View.GONE);
        etProxyPass.setVisibility(socks ? View.VISIBLE : View.GONE);
        rgProxyType.setEnabled(cbProxyEnabled.isChecked());
    }

    public void onProxyChanged(View view) {
        updateProxyVisibility();
        saveProxy();
    }

    private void saveProxy() {
        PreferencesHelper.setProxyEnabled(cbProxyEnabled.isChecked());
        PreferencesHelper.setProxyType(rbSocks5.isChecked() ? "socks5" : "mtproto");
        PreferencesHelper.setProxyHost(etProxyHost.getText().toString().trim());
        PreferencesHelper.setProxySecret(etProxySecret.getText().toString().trim());
        PreferencesHelper.setProxyUser(etProxyUser.getText().toString().trim());
        PreferencesHelper.setProxyPass(etProxyPass.getText().toString().trim());

        int port = 443;
        try {
            port = Integer.parseInt(etProxyPort.getText().toString().trim());
        } catch (Exception ignored) { }
        PreferencesHelper.setProxyPort(port);
    }

    public void onProxyTestClick(View view) {
        saveProxy();

        final TelegramTransport transport = LoginActivity.GetTransport();
        if (transport == null) {
            Toast.makeText(this, "Telegram client is not started yet", Toast.LENGTH_LONG).show();
            return;
        }

        btProxyTest.setEnabled(false);
        transport.applyProxyFromPreferences();
        transport.testProxy(new TelegramTransport.ProxyTestCallback() {
            @Override
            public void onResult(boolean ok, String info) {
                btProxyTest.setEnabled(true);
                Toast.makeText(SettingsActivity.this,
                        getString(ok ? R.string.ttm_proxy_ok : R.string.ttm_proxy_fail, info),
                        Toast.LENGTH_LONG).show();
            }
        });
    }

    public void onUnpairClick(View view) {
        if (LoginActivity.GetTransport() != null) LoginActivity.GetTransport().resetPairing();
    }

    public void onCloseClick(View view) {
        saveProxy();
        if (PreferencesHelper.getProxyEnabled()) {
            TelegramTransport transport = LoginActivity.GetTransport();
            if (transport != null) transport.applyProxyFromPreferences();
        }
        finish();
    }
}
