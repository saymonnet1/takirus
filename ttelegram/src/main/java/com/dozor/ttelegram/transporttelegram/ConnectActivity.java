package com.dozor.ttelegram.transporttelegram;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.dozor.common.proxy.ProxySettings;
import com.dozor.ttelegram.R;
import com.dozor.ttelegram.transporttelegram.preferences.PreferencesHelper;
import com.dozor.ttelegram.transporttelegram.transport.TelegramTransport;

/**
 * One place for the whole Telegram connection: account state, the pairing code,
 * the proxy state, and the buttons that start the QR login or the phone-code
 * login. Login itself still lives in LoginActivity and QrLoginActivity, this
 * screen is the hub the dashboard opens.
 */
public class ConnectActivity extends AppCompatActivity {

    /**
     * Phone login is hidden by default: Telegram delivers the code inside the
     * Telegram app of that account ("AuthenticationCodeTypeTelegramMessage"),
     * not by SMS, so users wait for an SMS that never arrives. Flip the switch
     * to bring the button back.
     */
    private static final boolean PHONE_LOGIN_ENABLED = true;

    private TextView tvAccount;
    private TextView tvChat;
    private TextView tvProxy;

    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            refresh();
            uiHandler.postDelayed(this, 700L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_telegram_connect);

        ProxySettings.init(this);

        tvAccount = findViewById(R.id.tvConnectAccount);
        tvChat = findViewById(R.id.tvConnectChat);
        tvProxy = findViewById(R.id.tvConnectProxy);

        // A blocked network must be visible before the user starts a login.
        checkServer();

        findViewById(R.id.btConnectQr).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startQr(); }
        });

        findViewById(R.id.btConnectCode).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startCode(); }
        });

        findViewById(R.id.btServerCheck).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { checkServer(); }
        });

        findViewById(R.id.btConnectSettings).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(ConnectActivity.this, SettingsActivity.class));
            }
        });

        findViewById(R.id.btConnectUnpair).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { unpair(); }
        });

        findViewById(R.id.btConnectClose).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
        uiHandler.removeCallbacks(tick);
        uiHandler.post(tick);
    }

    @Override
    protected void onPause() {
        uiHandler.removeCallbacks(tick);
        super.onPause();
    }

    private void startQr() {
        TelegramTransport transport = LoginActivity.GetTransport();
        if (transport == null) {
            Toast.makeText(this, R.string.ttm_connect_not_ready, Toast.LENGTH_LONG).show();
            return;
        }
        transport.requestQrCode();
        finish();
    }

    private void startCode() {
        if (LoginActivity.GetTransport() == null) {
            Toast.makeText(this, R.string.ttm_connect_not_ready, Toast.LENGTH_LONG).show();
            return;
        }
        LoginActivity.GetTransport().startLogin();
        finish();
    }

    private void unpair() {
        TelegramTransport transport = LoginActivity.GetTransport();
        if (transport != null) transport.resetPairing();
        refresh();
    }

    /** Reports whether Telegram is reachable, so a blocked network is visible before login. */
    private void checkServer() {
        final android.widget.TextView status = findViewById(R.id.tvServerStatus);
        final TelegramTransport transport = LoginActivity.GetTransport();
        if (status == null) return;

        status.setText(R.string.ttm_server_checking);
        if (transport == null) {
            status.setText(R.string.ttm_connect_not_ready);
            return;
        }

        transport.checkTelegramReachable(new TelegramTransport.ProxyTestCallback() {
            @Override
            public void onResult(final boolean ok, final String info) {
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        status.setText(ok
                                ? getString(R.string.ttm_server_ok, info)
                                : getString(R.string.ttm_server_fail));
                    }
                });
            }
        });
    }

    private void refresh() {
        TelegramTransport transport = LoginActivity.GetTransport();
        boolean authorized = transport != null && transport.isAuthorized();
        boolean revoked = transport != null && transport.isSessionRevoked();
        tvAccount.setText(revoked
                ? R.string.ttm_connect_account_revoked
                : (authorized ? R.string.ttm_connect_account_on : R.string.ttm_connect_account_off));

        // Once the account is authorised there is nothing to log into: offering
        // the buttons only produces "requestQrCodeAuthentication unexpected".
        boolean needsLogin = !authorized;
        showIf(R.id.btConnectQr, needsLogin);
        showIf(R.id.btConnectCode, needsLogin && PHONE_LOGIN_ENABLED);

        if (!authorized) {
            // A binding of a logged-out account is not a working chat.
            tvChat.setText(R.string.ttm_connect_chat_none);
        } else if (PreferencesHelper.existsChatId()) {
            tvChat.setText(R.string.ttm_connect_chat_paired);
        } else {
            int code = PreferencesHelper.getPairingCode();
            if (code >= 100 && code <= 999) {
                tvChat.setText(getString(R.string.ttm_connect_chat_code, String.valueOf(code)));
            } else {
                tvChat.setText(R.string.ttm_connect_chat_none);
            }
        }

        tvProxy.setText(getString(R.string.ttm_connect_proxy, ProxySettings.describe()));
    }
    /** Shows or hides a view by id without failing on a missing one. */
    private void showIf(int id, boolean visible) {
        android.view.View view = findViewById(id);
        if (view != null) {
            view.setVisibility(visible ? android.view.View.VISIBLE : android.view.View.GONE);
        }
    }
}