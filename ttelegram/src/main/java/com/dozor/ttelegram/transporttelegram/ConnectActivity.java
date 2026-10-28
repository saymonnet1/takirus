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

    /**
     * The user-account mode (QR and phone login) stays in the project but is not
     * offered: the bot mode is the supported way. Flip to true to bring the mode
     * switch and the account buttons back.
     */
    private static final boolean USER_MODE_ENABLED = false;

    /** Last reachability result, so the login buttons can warn instantly. */
    private Boolean serverOk;
    private long serverCheckedAt;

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

        findViewById(R.id.btModeToggle).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                TelegramTransport transport = LoginActivity.GetTransport();
                if (transport == null) {
                    Toast.makeText(ConnectActivity.this, R.string.ttm_connect_not_ready, Toast.LENGTH_LONG).show();
                    return;
                }
                transport.setBotMode(!transport.isBotMode());
                refresh();
            }
        });

        findViewById(R.id.btBotToken).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                TelegramTransport transport = LoginActivity.GetTransport();
                if (transport == null) {
                    Toast.makeText(ConnectActivity.this, R.string.ttm_connect_not_ready, Toast.LENGTH_LONG).show();
                    return;
                }
                ensureReachable(new Runnable() {
                    @Override public void run() { transport.requestBotTokenLogin(); }
                });
            }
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
        ensureReachable(new Runnable() {
            @Override public void run() {
                transport.requestQrCode();
                // The hub stays behind the login screen: back returns here.
            }
        });
    }

    private void startCode() {
        if (LoginActivity.GetTransport() == null) {
            Toast.makeText(this, R.string.ttm_connect_not_ready, Toast.LENGTH_LONG).show();
            return;
        }
        final TelegramTransport transport = LoginActivity.GetTransport();
        ensureReachable(new Runnable() {
            @Override public void run() {
                transport.startLogin();
                // The hub stays behind the login screen: back returns here.
            }
        });
    }

    private void unpair() {
        TelegramTransport transport = LoginActivity.GetTransport();
        if (transport != null) transport.resetPairing();
        refresh();
    }

    /**
     * Telegram reachability decides whether a login can work at all: a blocked
     * network needs a proxy first, otherwise the user just waits for a code that
     * can never arrive.
     */
    private void checkServer() {
        checkServer(null);
    }

    private void checkServer(final java.util.function.Consumer<Boolean> callback) {
        final TextView status = findViewById(R.id.tvServerStatus);
        final TelegramTransport transport = LoginActivity.GetTransport();

        if (status != null) status.setText(R.string.ttm_server_checking);
        if (transport == null) {
            if (status != null) status.setText(R.string.ttm_connect_not_ready);
            if (callback != null) callback.accept(false);
            return;
        }

        transport.checkTelegramReachable(new TelegramTransport.ProxyTestCallback() {
            @Override
            public void onResult(final boolean ok, final String info) {
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        serverOk = ok;
                        serverCheckedAt = System.currentTimeMillis();
                        if (status != null) {
                            status.setText(ok
                                    ? getString(R.string.ttm_server_ok, info)
                                    : getString(R.string.ttm_server_fail));
                            status.setTextColor(ok ? 0xFF00BFA5 : 0xFFE53935);
                        }
                        if (callback != null) callback.accept(ok);
                    }
                });
            }
        });
    }

    /** Runs the login action only after a fresh reachability check. */
    private void ensureReachable(final Runnable action) {
        boolean fresh = serverOk != null && System.currentTimeMillis() - serverCheckedAt < 60_000L;
        if (fresh && serverOk) {
            action.run();
            return;
        }
        if (fresh) {
            warnUnreachable(action);
            return;
        }
        checkServer(new java.util.function.Consumer<Boolean>() {
            @Override public void accept(Boolean ok) {
                if (ok) action.run();
                else warnUnreachable(action);
            }
        });
    }

    private void warnUnreachable(final Runnable retry) {
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(R.string.ttm_unreachable_title)
                .setMessage(R.string.ttm_unreachable_message)
                .setPositiveButton(R.string.ttm_configure_proxy, new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface dialog, int which) {
                        startActivity(new Intent(ConnectActivity.this, SettingsActivity.class));
                    }
                })
                .setNeutralButton(R.string.ttm_continue_anyway, new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface dialog, int which) {
                        retry.run();
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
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
        boolean botMode = transport != null && transport.isBotMode();

        if (!USER_MODE_ENABLED && !botMode && transport != null) {
            // Only the bot mode is offered, so a client authorised as a user (or
            // not authorised at all) is moved to the bot flow.
            if (!authorized) {
                transport.setBotMode(true);
                botMode = true;
            }
        }

        android.widget.TextView mode = findViewById(R.id.tvLoginMode);
        android.widget.Button modeButton = findViewById(R.id.btModeToggle);
        if (mode != null) {
            mode.setText(botMode ? R.string.ttm_mode_bot : R.string.ttm_mode_user);
        }
        if (modeButton != null) {
            modeButton.setText(botMode ? R.string.ttm_switch_to_user : R.string.ttm_switch_to_bot);
        }

        showIf(R.id.btConnectQr, USER_MODE_ENABLED && needsLogin && !botMode);
        showIf(R.id.btConnectCode, USER_MODE_ENABLED && needsLogin && !botMode && PHONE_LOGIN_ENABLED);
        showIf(R.id.btBotToken, needsLogin && botMode);
        showIf(R.id.tvLoginHint, USER_MODE_ENABLED && !botMode);
        showIf(R.id.tvLoginMode, USER_MODE_ENABLED);
        showIf(R.id.btModeToggle, USER_MODE_ENABLED);

        if (!authorized) {
            // A binding of a logged-out account is not a working chat.
            tvChat.setText(R.string.ttm_connect_chat_none);
        } else if (PreferencesHelper.existsChatId()) {
            tvChat.setText(R.string.ttm_connect_chat_paired);
        } else if (botMode) {
            tvChat.setText(R.string.ttm_connect_chat_bot_wait);
        } else {
            int code = PreferencesHelper.getPairingCode();
            if (code >= 100 && code <= 999) {
                tvChat.setText(getString(R.string.ttm_connect_chat_code, String.valueOf(code)));
            } else {
                tvChat.setText(R.string.ttm_connect_chat_none);
            }
        }

        tvProxy.setText(getString(R.string.ttm_connect_proxy, ProxySettings.describe()));

        // Telegram flood control: show the countdown instead of silent failures.
        TextView flood = findViewById(R.id.tvFloodStatus);
        if (flood != null) {
            // The limit only matters while there is nothing to log into.
            long seconds = (transport == null || authorized) ? 0 : transport.getFloodWaitSeconds();
            if (seconds > 0) {
                flood.setVisibility(View.VISIBLE);
                flood.setTextColor(0xFFE53935);
                flood.setText(getString(R.string.ttm_flood_status, humanDuration(seconds)));
            } else {
                flood.setVisibility(View.GONE);
            }
        }
    }
    /** Shows or hides a view by id without failing on a missing one. */
    private void showIf(int id, boolean visible) {
        android.view.View view = findViewById(id);
        if (view != null) {
            view.setVisibility(visible ? android.view.View.VISIBLE : android.view.View.GONE);
        }
    }
    /** "5 ч 12 мин" — long enough to be honest, short enough for one line. */
    private String humanDuration(long seconds) {
        long hours = seconds / 3600;
        long minutes = (seconds % 3600 + 59) / 60;
        if (hours > 0) return hours + " ч " + minutes + " мин";
        return Math.max(1, minutes) + " мин";
    }
}