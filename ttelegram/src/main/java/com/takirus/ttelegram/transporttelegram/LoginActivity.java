package com.takirus.ttelegram.transporttelegram;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.takirus.ttelegram.R;
import com.takirus.common.proxy.ProxySettings;
import com.takirus.ttelegram.transporttelegram.preferences.PreferencesHelper;
import com.takirus.ttelegram.transporttelegram.transport.TelegramTransport;


public class LoginActivity extends Activity {
    public final static String _LOGIN_PARAM = "LOGIN_PARAM";
    public final static String _PARAM_PHONE = "_PARAM_PHONE";
    /** Bot authorisation: the field takes the @BotFather token. */
    public final static String _PARAM_BOT_TOKEN = "_PARAM_BOT_TOKEN";
    public final static String _PARAM_TCODE = "_PARAM_CODE_TELEGRAM";
    public final static String _PARAM_UCODE = "_PARAM_CODE_USER";
    public final static String _PARAM_PASSWORD = "_PARAM_PASSWORD";
    public final static String _PARAM_UCODE_VAL = "_PARAM_CODE_USER_VAL";
    public final static String _PARAM_PASSHINT_VAL = "_PARAM_PASSHINT_VAL";
    public final static String _PARAM_EMAIL = "_PARAM_EMAIL";
    public final static String _PARAM_EMAIL_CODE = "_PARAM_EMAIL_CODE";

    String currentMode;


    EditText edPhone;
    EditText edCode;
    EditText edPass;

    Button btNext1;
    Button btNext2;
    Button btPass;
    Button btResendCode;
    Button btRestartLogin;
    Button btProxyCheck;
    Button btQrLogin;
    CheckBox cbProxy;
    EditText etProxyHost;
    EditText etProxyPort;
    EditText etProxySecret;
    LinearLayout llProxy;

    LinearLayout llPhone;
    LinearLayout llCode;
    LinearLayout llCodeUser;
    LinearLayout llPassword;

    static LoginActivity _LoginActivity;

    /** Guards the token submit button: one request at a time. */
    private boolean submitting;
    private final android.os.Handler submitHandler =
            new android.os.Handler(android.os.Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ProxySettings.init(this);

        _LoginActivity = this;

        setContentView(R.layout.activity_telegram_login);

        ImageView logo  = findViewById(R.id.ivLogo);
        //logo.setImageDrawable(getResources().getDrawable(R.drawable.logo));

        edPhone = findViewById(R.id.etPhoneNum);
        edCode = findViewById(R.id.etCode);
        edPass = findViewById(R.id.edPass);
        btNext1 = findViewById(R.id.btNext1);
        btNext2 = findViewById(R.id.btNext2);
        btResendCode = findViewById(R.id.btResendCode);

        updateStatusLine();
        btRestartLogin = findViewById(R.id.btRestartLogin);
        btProxyCheck = findViewById(R.id.btProxyCheck);
        btQrLogin = findViewById(R.id.btQrLogin);
        cbProxy = findViewById(R.id.cbProxy);
        etProxyHost = findViewById(R.id.etProxyHost);
        etProxyPort = findViewById(R.id.etProxyPort);
        etProxySecret = findViewById(R.id.etProxySecret);
        llProxy = findViewById(R.id.llProxy);

        cbProxy.setChecked(PreferencesHelper.getProxyEnabled());
        etProxyHost.setText(PreferencesHelper.getProxyHost());
        etProxyPort.setText(String.valueOf(PreferencesHelper.getProxyPort()));
        etProxySecret.setText(PreferencesHelper.getProxySecret());

        edPhone.setText(PreferencesHelper.getPhoneNum());

        llPhone = findViewById(R.id.llPhone);
        llCode = findViewById(R.id.llCode);
        llCodeUser = findViewById(R.id.llCodeUser);
        llPassword = findViewById(R.id.llPassword);


        applyMode(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        applyMode(intent);
    }

    /** Shows the widgets that belong to the requested login step. */
    private void applyMode(Intent intent) {
        String mode = intent.getStringExtra(_LOGIN_PARAM);
        if (mode == null) mode = _PARAM_PHONE;

        // With the user mode switched off, any old entry point still lands on the
        // token screen instead of the phone/QR form.
        if (!TelegramTransport.USER_MODE_ENABLED
                && (_PARAM_PHONE.equals(mode) || _PARAM_TCODE.equals(mode))) {
            mode = _PARAM_BOT_TOKEN;
        }
        currentMode = mode;

        // A new login attempt starts unlocked, even if the previous one is still
        // waiting for its answer.
        resetSubmit();

        // The same activity instance is reused, so start from the full layout.
        llPhone.setVisibility(View.VISIBLE);
        llCode.setVisibility(View.VISIBLE);
        llCodeUser.setVisibility(View.VISIBLE);
        llPassword.setVisibility(View.VISIBLE);
        llProxy.setVisibility(View.GONE);
        btQrLogin.setVisibility(View.GONE);
        btRestartLogin.setVisibility(View.GONE);
        btResendCode.setVisibility(View.GONE);
        btNext1.setVisibility(View.VISIBLE);
        btNext2.setVisibility(View.VISIBLE);

        if (mode.equals(_PARAM_BOT_TOKEN)) {
            llCode.setVisibility(View.GONE);
            llCodeUser.setVisibility(View.GONE);
            llPassword.setVisibility(View.GONE);
            llProxy.setVisibility(View.VISIBLE);

            ((TextView) findViewById(R.id.tvRegInfo)).setText(getText(R.string.ttm_bot_token_need));
            // A bot token is ~46 characters: hide the label and let the field take
            // the whole width, scroll horizontally instead of clipping the text.
            findViewById(R.id.tvPhoneLabel).setVisibility(View.GONE);
            // The field is declared as a phone number input; a token needs letters,
            // digits and the colon, otherwise the keyboard drops everything.
            edPhone.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                    | android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
            edPhone.setTypeface(android.graphics.Typeface.MONOSPACE);
            edPhone.setSingleLine(true);
            edPhone.setHorizontallyScrolling(true);
            edPhone.setTextSize(13f);
            edPhone.setHint("123456789:AA...");
            edPhone.setText(PreferencesHelper.getBotToken());
        }
        else if (mode.equals(_PARAM_PHONE)) {
            findViewById(R.id.tvPhoneLabel).setVisibility(View.VISIBLE);
            ((TextView) findViewById(R.id.tvPhoneLabel)).setText(R.string.ttm_phone);
            edPhone.setInputType(android.text.InputType.TYPE_CLASS_PHONE);
            edPhone.setTypeface(android.graphics.Typeface.DEFAULT);
            edPhone.setSingleLine(true);
            edPhone.setHorizontallyScrolling(true);
            edPhone.setTextSize(16f);
            edPhone.setHint("");
            llCode.setVisibility(View.GONE);
            llCodeUser.setVisibility(View.GONE);
            llPassword.setVisibility(View.GONE);
            llProxy.setVisibility(View.VISIBLE);
            btQrLogin.setVisibility(View.VISIBLE);

            ((TextView) findViewById(R.id.tvRegInfo)).setText(getText(R.string.ttm_phone_need));
        }
        else if (mode.equals(_PARAM_TCODE)) {
            llPhone.setVisibility(View.GONE);
            llCodeUser.setVisibility(View.GONE);
            llPassword.setVisibility(View.GONE);
            btRestartLogin.setVisibility(View.VISIBLE);

            updateCodeHint();
        }
        else if (mode.equals(_PARAM_UCODE)) {
            llPhone.setVisibility(View.GONE);
            llCode.setVisibility(View.GONE);
            btNext1.setVisibility(View.GONE);
            btNext2.setVisibility(View.GONE);
            llPassword.setVisibility(View.GONE);

            ((TextView) findViewById(R.id.chkCode)).setText(intent.getStringExtra(_PARAM_UCODE_VAL));
            ((TextView) findViewById(R.id.tvRegInfo)).setText(getText(R.string.ttm_pairing_wait));
        }
        else if (mode.equals(_PARAM_EMAIL)) {
            llCode.setVisibility(View.GONE);
            llCodeUser.setVisibility(View.GONE);
            llPassword.setVisibility(View.GONE);

            ((TextView) findViewById(R.id.tvRegInfo)).setText("Enter the email address bound to this Telegram account");
        }
        else if (mode.equals(_PARAM_EMAIL_CODE)) {
            llPhone.setVisibility(View.GONE);
            llCodeUser.setVisibility(View.GONE);
            llPassword.setVisibility(View.GONE);

            ((TextView) findViewById(R.id.tvRegInfo)).setText("Enter the code Telegram sent to the email address");
        }
        else if (mode.equals(_PARAM_PASSWORD)) {
            llPhone.setVisibility(View.GONE);
            llCode.setVisibility(View.GONE);
            llCodeUser.setVisibility(View.GONE);

            ((TextView) findViewById(R.id.tvRegInfo)).setText(intent.getStringExtra(_PARAM_PASSHINT_VAL));
        }
    }


    public void ConnectClick(View v){
        if (_PARAM_EMAIL.equals(currentMode)) {
            PreferencesHelper.SetEmail(edPhone.getText().toString());
        } else if (_PARAM_EMAIL_CODE.equals(currentMode)) {
            PreferencesHelper.emailCode = edCode.getText().toString();
        } else {
            PreferencesHelper.SetPhoneNum(edPhone.getText().toString());
            PreferencesHelper.code = edCode.getText().toString();
        }

        // Proxy has to be in place before the code request leaves the device.
        if (cbProxy.isChecked()) {
            saveProxyFromFields();
            int port = PreferencesHelper.getProxyPort();
            if (telegramTransport != null && port > 0)
                telegramTransport.applyProxy(PreferencesHelper.getProxyHost(), port);
        }

        if (telegramTransport == null) return;
        if (_PARAM_BOT_TOKEN.equals(currentMode)) {
            if (submitting) return;

            String token = edPhone.getText().toString().trim();
            if (token.isEmpty()) {
                showSubmitStatus(getString(R.string.ttm_bot_token_need), true);
                return;
            }

            beginSubmit();
            telegramTransport.submitBotToken(token);
            return;
        }
        if (_PARAM_PHONE.equals(currentMode)) {
            // Explicit request: the transport sends the number once, by digits only.
            telegramTransport.submitPhone(edPhone.getText().toString());
        } else {
            telegramTransport.connect();
        }
    }

    /** Locks the button and explains what is happening while Telegram answers. */
    private void beginSubmit() {
        submitting = true;
        if (btNext1 != null) {
            btNext1.setEnabled(false);
            btNext1.setText("…");
        }
        showSubmitStatus(getString(R.string.ttm_bot_token_checking), false);

        submitHandler.removeCallbacksAndMessages(null);
        submitHandler.postDelayed(new Runnable() {
            @Override public void run() {
                if (!submitting) return;
                resetSubmit();
                showSubmitStatus(getString(R.string.ttm_bot_token_no_answer), true);
            }
        }, 20000L);
    }

    private void resetSubmit() {
        submitting = false;
        submitHandler.removeCallbacksAndMessages(null);
        if (btNext1 != null) {
            btNext1.setEnabled(true);
            btNext1.setText(">>");
        }
    }

    private void showSubmitStatus(String text, boolean error) {
        android.widget.TextView status = findViewById(R.id.tvLoginStatus);
        if (status == null) return;
        status.setTextColor(error ? 0xFFE53935 : 0xFF00BFA5);
        status.setText(text);
    }

    private void saveProxyFromFields() {
        PreferencesHelper.setProxyEnabled(cbProxy.isChecked());
        // The type (MTProto / SOCKS5) is chosen in the module settings.
        PreferencesHelper.setProxyHost(etProxyHost.getText().toString().trim());
        PreferencesHelper.setProxySecret(etProxySecret.getText().toString().trim());
        int port = 443;
        try {
            port = Integer.parseInt(etProxyPort.getText().toString().trim());
        } catch (Exception ignored) { }
        PreferencesHelper.setProxyPort(port);
    }

    public void QrLoginClick(View v) {
        if (telegramTransport == null) return;
        telegramTransport.requestQrCode();
    }

    public static TelegramTransport GetTransport() {
        return telegramTransport;
    }

    public void ProxyCheckClick(View v) {
        saveProxyFromFields();

        String host = PreferencesHelper.getProxyHost();
        int port = PreferencesHelper.getProxyPort();
        if (host.isEmpty() || port <= 0) {
            Toast.makeText(this, R.string.ttm_proxy_bad, Toast.LENGTH_LONG).show();
            return;
        }
        if (telegramTransport == null) return;

        btProxyCheck.setEnabled(false);
        telegramTransport.applyProxy(host, port);
        telegramTransport.testProxy(
                new com.takirus.ttelegram.transporttelegram.transport.TelegramTransport.ProxyTestCallback() {
                    @Override
                    public void onResult(boolean ok, String info) {
                        btProxyCheck.setEnabled(true);
                        Toast.makeText(LoginActivity.this,
                                getString(ok ? R.string.ttm_proxy_ok : R.string.ttm_proxy_fail, info),
                                Toast.LENGTH_LONG).show();
                    }
                });
    }

    /** Re-reads the code hint, e.g. after Telegram switched the delivery to SMS. */
    private void updateCodeHint() {
        String hint = telegramTransport == null ? null : telegramTransport.getCodeHint();
        String text = getString(R.string.ttm_code_need);
        if (hint != null && !hint.isEmpty()) text = hint + "\n\n" + text;
        ((TextView) findViewById(R.id.tvRegInfo)).setText(text);

        // Only offered when the server has already allowed another delivery attempt.
        boolean canResend = telegramTransport != null && telegramTransport.canResendCode();
        btResendCode.setVisibility(canResend ? View.VISIBLE : View.GONE);
    }

    /** Called from the transport when a request fails; the reason is worth showing. */
    public static void showError(final String message) {
        if (_LoginActivity == null || message == null) return;
        _LoginActivity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                Toast.makeText(_LoginActivity, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    /** Called from the transport when a new code description arrives. */
    public static void refreshHint() {
        if (_LoginActivity != null && _PARAM_TCODE.equals(_LoginActivity.currentMode))
            _LoginActivity.updateCodeHint();
    }

    public void RestartLoginClick(View v){
        if (telegramTransport == null) return;
        telegramTransport.resetAuth();
        Toast.makeText(this, R.string.ttm_resend_requested, Toast.LENGTH_LONG).show();
    }

    public void ResendCodeClick(View v){
        if (telegramTransport == null) return;
        boolean requested = telegramTransport.resendCode();
        Toast.makeText(this,
                requested ? R.string.ttm_resend_requested : R.string.ttm_resend_unavailable,
                Toast.LENGTH_LONG).show();
    }

    public void PasswordClick(View v){
        if (telegramTransport == null) return;
        PreferencesHelper.pass = edCode.getText().toString();
        telegramTransport.connect();
    }
    /** Finishes the current login screen without dropping the transport. */
    public static void finishCurrent(){
        if (_LoginActivity != null) {
            _LoginActivity.finish();
            _LoginActivity = null;
        }
    }

    /** Closes the login screens but keeps the transport reachable from settings. */
    public static void close(){
        finishCurrent();
    }

    /** The transport answered (or failed): let the user press ">>" again. */
    public static void resetLoginSubmit() {
        final LoginActivity activity = _LoginActivity;
        if (activity == null) return;
        activity.runOnUiThread(new Runnable() {
            @Override public void run() {
                if (!activity.isFinishing()) activity.resetSubmit();
            }
        });
    }

    /** Called when the module is destroyed: the transport must not be used anymore. */
    public static void clearTransport(){
        telegramTransport = null;
    }

    static TelegramTransport telegramTransport;
    public static void SetTransport(TelegramTransport t){
        telegramTransport = t;
    }

    /**
     * One line above the form: either the Telegram flood countdown or whether the
     * servers are reachable at all. Both decide whether asking for a code makes
     * sense, so they are shown before the user types anything.
     */
    private void updateStatusLine() {
        final TextView status = findViewById(R.id.tvLoginStatus);
        if (status == null || telegramTransport == null) return;

        long flood = telegramTransport.getFloodWaitSeconds();
        if (flood > 0) {
            status.setTextColor(0xFFE53935);
            status.setText(getString(R.string.ttm_flood_status, humanDuration(flood)));
            return;
        }

        telegramTransport.checkTelegramReachable(new TelegramTransport.ProxyTestCallback() {
            @Override
            public void onResult(final boolean ok, final String info) {
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        status.setTextColor(ok ? 0xFF00BFA5 : 0xFFE53935);
                        status.setText(ok
                                ? getString(R.string.ttm_server_ok, info)
                                : getString(R.string.ttm_unreachable_message));
                    }
                });
            }
        });
    }

    private String humanDuration(long seconds) {
        long hours = seconds / 3600;
        long minutes = (seconds % 3600 + 59) / 60;
        if (hours > 0) return hours + " ч " + minutes + " мин";
        return Math.max(1, minutes) + " мин";
    }
    @Override
    protected void onDestroy() {
        submitHandler.removeCallbacksAndMessages(null);
        // Leaving the screen by back must not be undone by the pump loop.
        if (telegramTransport != null && !isChangingConfigurations()) {
            telegramTransport.cancelLoginRequest();
        }
        super.onDestroy();
    }
}