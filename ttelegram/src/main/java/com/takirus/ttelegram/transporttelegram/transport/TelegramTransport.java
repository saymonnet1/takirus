package com.takirus.ttelegram.transporttelegram.transport;

import android.content.Context;
import android.content.Intent;
import android.graphics.BitmapFactory;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import org.drinkless.tdlib.Client;
import org.drinkless.tdlib.TdApi;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Random;
import java.util.Timer;
import java.util.TimerTask;

import com.takirus.common.FileLog;
import com.takirus.common.commands.CommandBus;
import com.takirus.common.proxy.ProxyEntry;
import com.takirus.common.proxy.ProxySettings;
import com.takirus.framework.common.Log;
import com.takirus.framework.common.MessageFactory;
import com.takirus.ttelegram.IAcnivityCallback;
import com.takirus.framework.interfaces.ILogger;
import com.takirus.framework.interfaces.IMessageReceiver;
import com.takirus.framework.interfaces.IMessageSend;
import com.takirus.framework.interfaces.IMessageSendFile;
import com.takirus.framework.interfaces.IMessageSendPhoto;
import com.takirus.framework.interfaces.IMessageSendText;
import com.takirus.framework.interfaces.ITransport;
import com.takirus.ttelegram.BuildConfig;
import com.takirus.ttelegram.transporttelegram.LoginActivity;
import com.takirus.ttelegram.transporttelegram.QrLoginActivity;
import com.takirus.ttelegram.transporttelegram.preferences.PreferencesHelper;

/**
 * TDLib 1.8 transport in userbot mode: the account is authorised with a phone
 * number, a login code and (if set) a two-step password. No Bot API is used.
 *
 * The old implementation was written for TDLib 1.3/1.4 and could not be ported
 * line by line: the Java package, Client.create() signature and nearly every
 * request class changed. Incoming text messages are offered to CommandBus, so
 * modules (the detector) can be driven remotely.
 */
public class TelegramTransport
        implements Client.ResultHandler, Client.ExceptionHandler, ITransport {

    /**
     * User-account login (QR/phone) stays implemented but is not offered: the bot
     * token is the supported way. Flip to true to bring it back everywhere.
     */
    public static final boolean USER_MODE_ENABLED = false;

    private static final String LOG_TAG = "ttm";

    private final ILogger logger = Log.Instance();
    private final Context context;
    private final IMessageReceiver receiver;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    /** Temporary photo files, removed once TDLib confirms the message was sent. */
    private final java.util.Map<Long, File> pendingPhotoFiles =
            java.util.Collections.synchronizedMap(new java.util.HashMap<Long, File>());

    private volatile Client client;
    private volatile TdApi.AuthorizationState authState;
    private volatile boolean ready;
    private boolean parametersSent;

    private Timer pumpTimer;
    /** Re-checks the proxy list and switches when the active server dies. */
    private Timer proxyWatchdog;
    private long lastProxySwitchAt;
    private String loginShownFor = "";
    private String lastSent = "";
    private String qrShownLink = "";
    private String pairingCode = "";

    /** Sent once, right after the chat is paired: the whole command surface. */
    /** After pairing the chat gets exactly what /help prints. */
    private static final String PAIRING_WELCOME = com.takirus.common.commands.CommandHelp.TEXT;
    /** Online status heartbeat, the same 5 minute cadence the old build used. */
    private static final long ONLINE_INTERVAL_MS = 5 * 60 * 1000L;
    /** Liveness probe: ask TDLib for the current user once a minute. */
    private static final long PING_INTERVAL_MS = 60 * 1000L;
    /** No answer for this long means the session is dead and must be recreated. */
    private static final long PONG_TIMEOUT_MS = 5 * 60 * 1000L;

    private volatile long lastUpdateAt = System.currentTimeMillis();
    private long lastPingAt = 0;
    private volatile long lastPongAt = System.currentTimeMillis();
    private long lastOnlineAt = 0;
    private boolean restarting;
    /** A restart is in flight: the old client is closing, the new one waits. */
    private volatile boolean restartPending;
    /** The local TDLib database must be dropped once the old client is gone. */
    private volatile boolean dbResetPending;
    /** The login screen is opened on request, not on every app start. */
    private volatile boolean loginRequested;
    /** True after a session that used to work was logged out from another device. */
    private volatile boolean sessionRevoked;
    /** Telegram rejected the bot token: never resend it automatically. */
    private volatile boolean botTokenRejected;
    /** A QR login is in flight: do not fall back to the phone step. */
    private volatile boolean qrPending;
    /** The user just asked for a code: send the stored number on the next tick. */
    private volatile boolean phoneSubmitRequested;
    /** The account has been authorised at least once in this process. */
    private volatile boolean wasAuthorized;
    private long lastRestartAt = 0;
    private volatile TdApi.AuthenticationCodeInfo codeInfo;

    /** Buttons for the chat: reply menu and inline panels. */
    private final BotUi botUi = new BotUi(this);

    public TelegramTransport(Context c, IMessageReceiver r) {
        context = c;
        receiver = r;
        ProxySettings.init(c);
        purgePhotoCache();
        LoginActivity.SetTransport(this);
    }

    public BotUi getBotUi() {
        return botUi;
    }

    /** Kept for compatibility with the old login screen. */
    public void setAcnivityCallback(IAcnivityCallback c) {
        // The login screen talks to the transport through preferences and connect().
    }

    /** Written to motion.log, so auth problems are visible without raising the log level. */
    private void diag(String message) {
        String line = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(new Date())
                + " ttm " + message + "\n";
        FileLog.append("motion.log", line);
        logger.warn("ttelegram: " + message);
        // warn, not info: the default app log level is WARN, and auth failures must be visible in logcat
    }

    /** TDLib keeps its own log; it is where server-side auth errors actually appear. */
    private void configureTdlibLogging() {
        try {
            File dir = new File(context.getFilesDir(), "tdlib");
            if (!dir.exists() && !dir.mkdirs()) return;
            Client.execute(new TdApi.SetLogVerbosityLevel(3));
            Client.execute(new TdApi.SetLogStream(new TdApi.LogStreamFile(
                    new File(dir, "tdlib.log").getAbsolutePath(), 5L * 1024 * 1024, false)));
            diag("tdlib log file: " + new File(dir, "tdlib.log").getAbsolutePath());
        } catch (Throwable e) {
            logger.error(e);
        }
    }

    public void connect() {
        if (client != null) {
            pump();
            return;
        }

        if (BuildConfig.TELEGRAM_API_ID == 0
                || BuildConfig.TELEGRAM_API_HASH == null
                || BuildConfig.TELEGRAM_API_HASH.trim().isEmpty()) {
            logger.error("ttelegram: telegram.api_id/api_hash are missing in local.properties");
            return;
        }

        configureTdlibLogging();
        client = Client.create(this, this, this);
        applyProxyFromPreferences();
        startPump();
        startProxyWatchdog();
        diag("TDLib client created, apiId=" + BuildConfig.TELEGRAM_API_ID);
    }

    /** Human readable explanation of where the login code was sent. */
    public String getCodeHint() {
        TdApi.AuthenticationCodeInfo info = codeInfo;
        if (info == null || info.type == null) return null;

        String number = info.phoneNumber;
        String prefix = (number == null || number.isEmpty())
                ? ""
                : context.getString(com.takirus.ttelegram.R.string.ttm_code_for_number, number) + "\n";

        switch (info.type.getConstructor()) {
            case TdApi.AuthenticationCodeTypeTelegramMessage.CONSTRUCTOR:
                return prefix + context.getString(com.takirus.ttelegram.R.string.ttm_code_sent_in_app);
            case TdApi.AuthenticationCodeTypeSms.CONSTRUCTOR:
            case TdApi.AuthenticationCodeTypeSmsWord.CONSTRUCTOR:
            case TdApi.AuthenticationCodeTypeSmsPhrase.CONSTRUCTOR:
                return prefix + context.getString(com.takirus.ttelegram.R.string.ttm_code_sent_sms);
            case TdApi.AuthenticationCodeTypeCall.CONSTRUCTOR:
                return "the code will be dictated by an incoming call";
            case TdApi.AuthenticationCodeTypeFlashCall.CONSTRUCTOR:
                return "the incoming call number contains the code";
            case TdApi.AuthenticationCodeTypeMissedCall.CONSTRUCTOR:
                return "the code is the last digits of the missed call number";
            default:
                return null;
        }
    }

    /**
     * TDLib allows a resend only after the server offered an alternative delivery
     * type (codeInfo.nextType), otherwise it answers "Authentication code can't be resend".
     */
    public boolean canResendCode() {
        TdApi.AuthenticationCodeInfo info = codeInfo;
        return info != null && info.nextType != null;
    }

    /** Photos are deleted after sending, so anything here is a leftover. */
    private void purgePhotoCache() {
        try {
            File dir = new File(context.getCacheDir(), "ttm");
            File[] files = dir.listFiles();
            if (files == null) return;
            for (File file : files) file.delete();
        } catch (Exception ignored) { }
    }

    /**
     * The session was terminated from another device (Telegram → Devices →
     * terminate). The chat binding belongs to that session, so it is dropped and
     * the user is asked to log in again instead of staring at a stale "connected".
     */
    private void onSessionLost() {
        sessionRevoked = true;
        ready = false;
        PreferencesHelper.SetChatId(0);
        PreferencesHelper.setPairingCode(0);
        PreferencesHelper.setSessionRevoked(true);
        diag("session revoked from another device: chat binding cleared, QR login required");

        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                // A toast, not the login screen: the user may be anywhere in the app.
                android.widget.Toast.makeText(context,
                        com.takirus.ttelegram.R.string.ttm_session_revoked,
                        android.widget.Toast.LENGTH_LONG).show();
            }
        });
    }

    /**
     * Clears the command menu of the bot.
     *
     * The menu duplicated /help and confused users who expected it to do something;
     * the buttons and the help text are enough. An empty list removes the menu that
     * older versions published.
     */
    private void clearBotCommands() {
        Client c = client;
        if (c == null) return;

        try {
            TdApi.SetCommands request = new TdApi.SetCommands(
                    new TdApi.BotCommandScopeDefault(), "", new TdApi.BotCommand[0]);
            c.send(request, new Client.ResultHandler() {
                @Override
                public void onResult(TdApi.Object object) {
                    if (object != null && object.getConstructor() == TdApi.Error.CONSTRUCTOR) {
                        TdApi.Error error = (TdApi.Error) object;
                        diag("clearCommands failed: " + error.code + " " + error.message);
                    } else {
                        diag("bot command menu cleared");
                    }
                }
            });
        } catch (Exception e) {
            logger.error(e);
        }
    }

    /** True when the account was logged out from another device (survives restarts). */
    public boolean isSessionRevoked() {
        return sessionRevoked || PreferencesHelper.isSessionRevoked();
    }

    /**
     * The chat binding belongs to a Telegram account. If a different account signs
     * in, the stored chat id would point at someone else's chat, so it is dropped
     * and a fresh pairing code is issued.
     */
    private void bindChatToAccount() {
        Client c = client;
        if (c == null) return;

        try {
            c.send(new TdApi.GetMe(), new Client.ResultHandler() {
                @Override
                public void onResult(TdApi.Object object) {
                    if (object == null || object.getConstructor() != TdApi.User.CONSTRUCTOR) return;

                    TdApi.User me = (TdApi.User) object;

                    // A stored session may belong to the other mode (a user session
                    // while the bot mode is selected). TDLib then refuses the bot
                    // token with "checkAuthenticationBotToken unexpected", so the
                    // mismatched account is logged out by starting from a clean
                    // database.
                    boolean isBotAccount = me.type != null
                            && me.type.getConstructor() == TdApi.UserTypeBot.CONSTRUCTOR;
                    if (PreferencesHelper.getBotMode() != isBotAccount) {
                        diag("account type does not match the selected mode: restarting clean");
                        beginRestart(true);
                        return;
                    }

                    if (isBotAccount) {
                        // Fill the Telegram command menu with the short aliases.
                        clearBotCommands();
                    }

                    long stored = PreferencesHelper.getTelegramUserId();
                    if (stored != 0 && stored != me.id) {
                        PreferencesHelper.SetChatId(0);
                        PreferencesHelper.setPairingCode(0);
                        PreferencesHelper.setSessionRevoked(false);
                        diag("another Telegram account signed in: chat binding and pairing code cleared");
                    }
                    PreferencesHelper.setTelegramUserId(me.id);

                    mainHandler.post(new Runnable() {
                        @Override public void run() {
                            if (PreferencesHelper.existsChatId()) {
                                LoginActivity.close();
                            } else if (PreferencesHelper.getBotMode()) {
                                diag("bot authorised: waiting for /start in the bot chat");
                                LoginActivity.close();
                            } else {
                                startPairing();
                            }
                        }
                    });
                }
            });
        } catch (Exception e) {
            logger.error(e);
        }
    }

    /** Asks TDLib for the current user; the answer proves the session is alive. */
    private void ping() {
        Client c = client;
        if (c == null) return;
        try {
            c.send(new TdApi.GetMe(), new Client.ResultHandler() {
                @Override
                public void onResult(TdApi.Object object) {
                    lastPongAt = System.currentTimeMillis();
                    if (object != null && object.getConstructor() == TdApi.Error.CONSTRUCTOR) {
                        diag("getMe failed: " + ((TdApi.Error) object).message);
                    }
                }
            });
        } catch (Exception e) {
            logger.error(e);
        }
    }

    /** True once TDLib has completed authorisation. */
    public boolean isAuthorized() {
        return ready;
    }

    /** Opens the phone-number screen now; called from the Telegram hub. */
    /**
     * Telegram answers 429 "Too Many Requests: retry after N" when the same number
     * asks for codes too often. The deadline is kept, and further attempts are
     * refused locally with a human message instead of poking the server again.
     */
    private void rememberFloodWait(String message) {
        long seconds = 0;
        if (message != null) {
            java.util.regex.Matcher m =
                    java.util.regex.Pattern.compile("retry after (\\d+)").matcher(message);
            if (m.find()) {
                try { seconds = Long.parseLong(m.group(1)); } catch (Exception ignored) { }
            }
        }
        if (seconds <= 0) seconds = 300;
        PreferencesHelper.setFloodUntil(System.currentTimeMillis() + seconds * 1000L);
    }

    /** Seconds left before Telegram accepts another attempt; 0 when not limited. */
    public long getFloodWaitSeconds() {
        long until = PreferencesHelper.getFloodUntil();
        long left = until - System.currentTimeMillis();
        return left > 0 ? (left + 999) / 1000 : 0;
    }

    public String floodMessage() {
        long seconds = getFloodWaitSeconds();
        if (seconds <= 0) return "";
        long minutes = (seconds + 59) / 60;
        return context.getString(com.takirus.ttelegram.R.string.ttm_flood_wait, minutes);
    }

    /** Sends a @BotFather token; the bot becomes the account of this client. */
    public void submitBotToken(String raw) {
        String token = raw == null ? "" : raw.trim();
        if (token.isEmpty()) {
            LoginActivity.showError("enter the bot token");
            return;
        }

        PreferencesHelper.setBotToken(token);
        PreferencesHelper.setBotMode(true);
        botTokenRejected = false;
        loginRequested = true;
        qrPending = false;
        lastSent = "";
        diag("bot token accepted from the user");

        // checkAuthenticationBotToken is only accepted in the "wait phone number"
        // state, so a session that is already authorised must be dropped first.
        // The pump sends the token as soon as the fresh client asks for a phone.
        beginRestart(true);
    }

    public boolean isUserModeEnabled() { return USER_MODE_ENABLED; }

    /** Opens the token screen; used by the hub when the bot mode is chosen. */
    public void requestBotTokenLogin() {
        loginRequested = true;
        qrPending = false;
        loginShownFor = "";
        openLogin(LoginActivity._PARAM_BOT_TOKEN);
    }

    /** Switches between a user account and a bot; the login restarts from scratch. */
    public void setBotMode(boolean botMode) {
        if (PreferencesHelper.getBotMode() == botMode) return;
        PreferencesHelper.setBotMode(botMode);
        PreferencesHelper.setBotToken("");
        diag("login mode switched: " + (botMode ? "bot" : "user account"));
        beginRestart(true);
    }

    public boolean isBotMode() { return PreferencesHelper.getBotMode(); }

    /**
     * The user left the login screen: stop re-opening it on every pump tick.
     */
    public void cancelLoginRequest() {
        loginRequested = false;
        qrPending = false;
        loginShownFor = "";
    }

    /** Called by the login screen: the number is sent exactly once, on request. */
    public void submitPhone(String raw) {
        if (getFloodWaitSeconds() > 0) {
            LoginActivity.showError(floodMessage());
            diag("phone submission refused: Telegram flood wait still active");
            return;
        }
        String phone = normalizePhone(raw);
        if (phone.isEmpty()) {
            LoginActivity.showError("enter the phone number");
            return;
        }
        PreferencesHelper.SetPhoneNum(phone);
        loginRequested = true;
        qrPending = false;
        phoneSubmitRequested = true;
        lastSent = "";
        diag("phone submitted by the user: " + mask(phone));
        if (client != null) pump();
    }

    public void startLogin() {
        loginRequested = true;
        qrPending = false;
        // An explicit tap always opens the screen, even if it was shown before.
        loginShownFor = "";
        diag("phone login requested by the user");
        openLogin(LoginActivity._PARAM_PHONE);
    }

    /** Starts the QR login flow; TDLib answers with a link to render as a QR code. */
    public void requestQrCode() {
        loginRequested = true;
        qrPending = true;
        diag("QR login requested");

        TdApi.AuthorizationState state = authState;
        boolean waitingForCode = state != null && (
                state.getConstructor() == TdApi.AuthorizationStateWaitCode.CONSTRUCTOR
                || state.getConstructor() == TdApi.AuthorizationStateWaitPassword.CONSTRUCTOR
                || state.getConstructor() == TdApi.AuthorizationStateWaitEmailAddress.CONSTRUCTOR
                || state.getConstructor() == TdApi.AuthorizationStateWaitEmailCode.CONSTRUCTOR);

        if (waitingForCode) {
            // A leftover code step from an earlier attempt would reject the QR
            // request ("requestQrCodeAuthentication unexpected"), so start clean.
            diag("QR requested while waiting for a code: resetting the login");
            beginRestart(true);
            mainHandler.postDelayed(new Runnable() {
                @Override public void run() { requestQrCodeNow(); }
            }, 3_000L);
            return;
        }

        requestQrCodeNow();
    }

    private void requestQrCodeNow() {
        send(new TdApi.RequestQrCodeAuthentication(new long[0]), "requestQrCode");
    }

    /** Forgets the paired chat and shows a fresh pairing code. */
    public void resetPairing() {
        PreferencesHelper.SetChatId(0);
        PreferencesHelper.setPairingCode(0);
        pairingCode = "";
        diag("pairing reset");
        if (ready) startPairing();
    }

    /**
     * Picks a three-digit code and shows it. The first chat that sends exactly
     * this code becomes the only chat the app talks to.
     */
    private void startPairing() {
        if (PreferencesHelper.getBotMode()) {
            // A bot cannot send anything first: it waits for the first /start and
            // treats that chat as the owner. Everyone else is ignored.
            pairingCode = "";
            PreferencesHelper.setPairingCode(0);
            diag("bot mode: waiting for the first /start to bind the chat");
            return;
        }

        int code = PreferencesHelper.getPairingCode();
        if (code < 100 || code > 999) {
            code = 100 + new Random().nextInt(900);
            PreferencesHelper.setPairingCode(code);
        }
        pairingCode = String.valueOf(code);
        diag("waiting for pairing code " + pairingCode);

        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                try {
                    Intent intent = new Intent(context, LoginActivity.class);
                    intent.putExtra(LoginActivity._LOGIN_PARAM, LoginActivity._PARAM_UCODE);
                    intent.putExtra(LoginActivity._PARAM_UCODE_VAL, pairingCode);
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                    context.startActivity(intent);
                } catch (Exception e) {
                    logger.error(e);
                }
            }
        });
    }

    private void openQr(final String link) {
        if (link == null || link.isEmpty()) return;
        if (link.equals(qrShownLink)) return;
        qrShownLink = link;
        diag("QR link ready");

        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                try {
                    // Telegram rotates the link every half a minute; updating the
                    // open screen keeps the camera focused on one code instead of
                    // a screen that is recreated under the user.
                    if (QrLoginActivity.isShown()) {
                        QrLoginActivity.update(link);
                        return;
                    }
                    Intent intent = new Intent(context, QrLoginActivity.class);
                    intent.putExtra(QrLoginActivity.EXTRA_LINK, link);
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                    context.startActivity(intent);
                } catch (Exception e) {
                    logger.error(e);
                }
            }
        });
    }

    private void closeQr() {
        if (qrShownLink.isEmpty()) return;
        qrShownLink = "";
        mainHandler.post(new Runnable() {
            @Override public void run() { QrLoginActivity.dismiss(); }
        });
    }

    /** Reports the outcome of a proxy check on the main thread. */
    public interface ProxyTestCallback {
        void onResult(boolean ok, String info);
    }

    private TdApi.Proxy buildProxy(ProxyEntry entry) {
        if (ProxyEntry.TYPE_SOCKS5.equalsIgnoreCase(entry.type)) {
            return new TdApi.Proxy(entry.host, entry.port,
                    new TdApi.ProxyTypeSocks5(entry.user, entry.pass));
        }
        if (ProxyEntry.TYPE_HTTP.equalsIgnoreCase(entry.type)) {
            return new TdApi.Proxy(entry.host, entry.port,
                    new TdApi.ProxyTypeHttp(entry.user, entry.pass, false));
        }
        return new TdApi.Proxy(entry.host, entry.port,
                new TdApi.ProxyTypeMtproto(entry.secret));
    }

    private TdApi.Proxy buildProxy(String host, int port) {
        ProxyEntry entry = ProxySettings.getActive();
        if (entry == null) {
            entry = new ProxyEntry(PreferencesHelper.getProxyType(), host, port);
            entry.secret = PreferencesHelper.getProxySecret();
            entry.user = PreferencesHelper.getProxyUser();
            entry.pass = PreferencesHelper.getProxyPass();
        } else {
            entry = entry.copy();
            entry.host = host;
            entry.port = port;
        }
        return buildProxy(entry);
    }

    /**
     * Applies the proxy list. Every saved proxy is registered with TDLib, and the
     * active one is enabled; the rest stay in the list so auto-switching can
     * enable them without adding anything again.
     */
    public void applyProxyFromPreferences() {
        Client c = client;
        if (c == null) return;

        if (!PreferencesHelper.getProxyEnabled()) {
            diag("proxy disabled");
            try {
                c.send(new TdApi.DisableProxy(), new Client.ResultHandler() {
                    @Override public void onResult(TdApi.Object object) {
                        if (object != null && object.getConstructor() == TdApi.Error.CONSTRUCTOR)
                            diag("disableProxy failed: " + ((TdApi.Error) object).message);
                    }
                });
            } catch (Exception e) {
                logger.error(e);
            }
            return;
        }

        java.util.List<ProxyEntry> entries = ProxySettings.getEntries();
        if (entries.isEmpty()) {
            diag("proxy is enabled, but the list is empty");
            return;
        }

        String activeId = ProxySettings.getActiveId();
        for (ProxyEntry entry : entries) {
            if (!entry.isValid()) continue;
            addProxy(entry, entry.id.equals(activeId));
        }
        diag("proxy list applied: " + entries.size() + " entries, active " + activeId);
    }

    private void addProxy(final ProxyEntry entry, final boolean enable) {
        Client c = client;
        if (c == null) return;
        try {
            TdApi.Proxy proxy = buildProxy(entry);
            c.send(new TdApi.AddProxy(proxy, enable, "takirus:" + entry.id), new Client.ResultHandler() {
                @Override public void onResult(TdApi.Object object) {
                    if (object != null && object.getConstructor() == TdApi.Error.CONSTRUCTOR) {
                        diag("addProxy failed (" + entry.title() + "): "
                                + ((TdApi.Error) object).message);
                    } else if (enable) {
                        diag("proxy enabled: " + entry.title());
                    }
                }
            });
        } catch (Exception e) {
            logger.error(e);
        }
    }

    public void applyProxy(String host, int port) {
        ProxySettings.setHost(host);
        ProxySettings.setPort(port);
        applyProxyFromPreferences();
    }

    /** Pings one proxy through TDLib, records the result and reports it. */
    public void pingEntry(final ProxyEntry entry, final ProxyTestCallback callback) {
        Client c = client;
        if (c == null || entry == null || !entry.isValid()) {
            postProxyResult(callback, false, "client is not started");
            return;
        }

        final long started = System.currentTimeMillis();
        try {
            c.send(new TdApi.PingProxy(buildProxy(entry)), new Client.ResultHandler() {
                @Override
                public void onResult(TdApi.Object object) {
                    boolean ok = object != null && object.getConstructor() == TdApi.Seconds.CONSTRUCTOR;
                    long spent = ok
                            ? (long) (((TdApi.Seconds) object).seconds * 1000)
                            : System.currentTimeMillis() - started;
                    ProxySettings.setPingResult(entry.id, ok, ok ? spent : 0);

                    if (ok) {
                        diag("proxy ping ok (" + entry.title() + "): " + spent + " ms");
                        postProxyResult(callback, true, spent + " ms");
                    } else {
                        String why = object != null && object.getConstructor() == TdApi.Error.CONSTRUCTOR
                                ? ((TdApi.Error) object).message
                                : "no answer";
                        diag("proxy ping failed (" + entry.title() + "): " + why);
                        postProxyResult(callback, false, why);
                    }
                    maybeAutoSwitch();
                }
            });
        } catch (Exception e) {
            logger.error(e);
            postProxyResult(callback, false, String.valueOf(e.getMessage()));
        }
    }

    /** Pings the active proxy and reports the round-trip time. */
    public void testProxy(final ProxyTestCallback callback) {
        pingEntry(ProxySettings.getActive(), callback);
    }

    /**
     * Periodically checks every saved proxy and moves to a working one when the
     * active server stops answering. This is the same idea as Telegram's own
     * "auto-switch proxy", with the wait time taken from the settings.
     */
    private void startProxyWatchdog() {
        if (proxyWatchdog != null) return;
        proxyWatchdog = new Timer("ttm-proxy", true);
        proxyWatchdog.schedule(new TimerTask() {
            @Override public void run() {
                try {
                    if (!PreferencesHelper.getProxyEnabled()) return;
                    java.util.List<ProxyEntry> entries = ProxySettings.getEntries();
                    for (ProxyEntry entry : entries) pingEntry(entry, null);
                } catch (Exception e) {
                    logger.error(e);
                }
            }
        }, 3_000L, 5_000L);
    }

    /** Switches to a reachable proxy when the active one is down. */
    private void maybeAutoSwitch() {
        if (!ProxySettings.isEnabled() || !ProxySettings.isAutoSwitch()) return;

        ProxyEntry active = ProxySettings.getActive();
        if (active == null) return;

        boolean activeOk = false;
        boolean activeKnown = false;
        ProxyEntry fallback = null;

        for (ProxyEntry entry : ProxySettings.getEntries()) {
            if (entry.id.equals(active.id)) {
                activeKnown = entry.lastOk != null;
                activeOk = Boolean.TRUE.equals(entry.lastOk);
            } else if (fallback == null && Boolean.TRUE.equals(entry.lastOk)) {
                fallback = entry;
            }
        }

        if (!activeKnown || activeOk || fallback == null) return;

        long now = System.currentTimeMillis();
        if (now - lastProxySwitchAt < ProxySettings.getAutoSwitchSeconds() * 1000L) return;
        lastProxySwitchAt = now;

        diag("auto-switch proxy: " + active.title() + " -> " + fallback.title());
        ProxySettings.setActive(fallback.id);
        applyProxyFromPreferences();
    }
    /**
     * Checks whether Telegram can be reached at all: with a proxy configured the
     * proxy is tested (which pings Telegram through it), otherwise a plain TCP
     * connection to a production data centre is tried. Without this the user
     * would only learn about a blocked network after the login silently stalls.
     */
    public void checkTelegramReachable(final ProxyTestCallback callback) {
        String host = PreferencesHelper.getProxyHost();
        int port = PreferencesHelper.getProxyPort();

        if (PreferencesHelper.getProxyEnabled() && host != null && !host.trim().isEmpty() && port > 0) {
            testProxy(callback);
            return;
        }

        new Thread(new Runnable() {
            @Override
            public void run() {
                // Two production data centres: whichever answers first proves the
                // network path to Telegram exists.
                String[] endpoints = { "149.154.167.50", "149.154.175.50" };
                for (String endpoint : endpoints) {
                    long started = System.currentTimeMillis();
                    try (java.net.Socket socket = new java.net.Socket()) {
                        socket.connect(new java.net.InetSocketAddress(endpoint, 443), 4_000);
                        long spent = System.currentTimeMillis() - started;
                        postProxyResult(callback, true, String.format(Locale.US, "%.2f s", spent / 1000.0));
                        return;
                    } catch (Exception ignored) {
                        // try the next address
                    }
                }
                postProxyResult(callback, false, "no route to Telegram");
            }
        }, "ttm-reachability").start();
    }

    private void postProxyResult(final ProxyTestCallback callback, final boolean ok, final String info) {
        if (callback == null) return;
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                callback.onResult(ok, info);
            }
        });
    }

    /**
     * Drops the local TDLib database and starts the login from scratch, so a new
     * code is requested. Needed because the code request (and its hash) survives
     * app restarts, and an old code can never match a new request.
     */
    public void resetAuth() {
        diag("auth reset requested: dropping the local TDLib database");

        codeInfo = null;
        qrShownLink = "";
        beginRestart(true);
    }

    private static void deleteRecursively(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteRecursively(child);
        file.delete();
    }

    /** @return false when Telegram has not allowed a resend yet. */
    public boolean resendCode() {
        if (!canResendCode()) {
            diag("resend denied: nextType is null, the server has not offered another delivery yet");
            return false;
        }
        diag("resend code requested");
        send(new TdApi.ResendAuthenticationCode(new TdApi.ResendCodeReasonUserRequest()), "resendCode");
        return true;
    }

    public void destroy() {
        stopPump();
        ready = false;
        authState = null;
        Client c = client;
        client = null;
        if (c != null) {
            try {
                c.send(new TdApi.Close(), null);
            } catch (Exception e) {
                logger.error(e);
            }
        }
        mainHandler.post(new Runnable() {
            @Override public void run() { LoginActivity.close(); }
        });
    }

    //region authorisation

    private void startPump() {
        stopPump();
        pumpTimer = new Timer("ttm-auth", true);
        pumpTimer.schedule(new TimerTask() {
            @Override public void run() { pump(); }
        }, 1000, 1000);
    }

    /** Recreates the client without touching the local session: commands flow again. */
    private void restartClient() {
        if (restartPending) return;
        // Guard against a restart loop: closing a client can wobble its state a bit.
        long now = System.currentTimeMillis();
        if (now - lastRestartAt < 5_000L) return;
        lastRestartAt = now;
        beginRestart(false);
    }

    /**
     * Closing and reopening TDLib must not overlap: the new client cannot lock
     * td.binlog while the old one still holds it. So the old client is closed
     * first and the new one is created after a short pause, by which time TDLib
     * has released the database.
     */
    private void beginRestart(final boolean dropDatabase) {
        restartPending = true;
        restarting = true;
        dbResetPending = dropDatabase;

        Client old = client;
        client = null;
        ready = false;
        authState = null;
        parametersSent = false;
        loginShownFor = "";
        lastSent = "";
        stopPump();

        if (old != null) {
            try { old.send(new TdApi.Close(), null); } catch (Exception ignored) { }
        }

        mainHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                try {
                    if (dbResetPending) {
                        deleteRecursively(new File(context.getFilesDir(), "tdlib"));
                        dbResetPending = false;
                    }
                    restartPending = false;
                    restarting = false;
                    connect();
                } catch (Throwable e) {
                    logger.error(e);
                }
            }
        }, 2_000L);
    }
    private void stopPump() {
        if (pumpTimer != null) pumpTimer.cancel();
        pumpTimer = null;
    }

    private synchronized void pump() {
        TdApi.AuthorizationState state = authState;
        if (state == null || client == null) return;

        long now = System.currentTimeMillis();

        if (ready) {
            // Keep the account online only when the user asked for it.
            if (PreferencesHelper.GetNotifyOnline() && now - lastOnlineAt > ONLINE_INTERVAL_MS) {
                lastOnlineAt = now;
                send(new TdApi.SetOption("online", new TdApi.OptionValueBoolean(true)), null);
            }

            // A dead session does not report anything, so it is probed actively:
            // GetMe is cheap and its answer proves the session still works.
            if (now - lastPingAt > PING_INTERVAL_MS) {
                lastPingAt = now;
                ping();
            }
            if (now - lastPongAt > PONG_TIMEOUT_MS) {
                diag("no answer from TDLib for " + ((now - lastPongAt) / 60000) + " min, recreating the client");
                restartClient();
                return;
            }
        }

        try {
            switch (state.getConstructor()) {
                case TdApi.AuthorizationStateWaitTdlibParameters.CONSTRUCTOR:
                    if (!parametersSent) {
                        parametersSent = true;
                        sendTdlibParameters();
                    }
                    break;

                case TdApi.AuthorizationStateWaitPhoneNumber.CONSTRUCTOR: {
                    boolean lostSession = wasAuthorized && !sessionRevoked;
                    ready = false;
                    if (lostSession) {
                        onSessionLost();
                    } else if (PreferencesHelper.getBotMode()) {
                        // Bot authorisation: @BotFather token instead of a phone.
                        String token = PreferencesHelper.getBotToken();
                        if (token != null && !token.isEmpty() && !botTokenRejected) {
                            if (!("bot:" + token).equals(lastSent)) {
                                TdApi.CheckAuthenticationBotToken request =
                                        new TdApi.CheckAuthenticationBotToken();
                                request.token = token;
                                send(request, "checkBotToken");
                                lastSent = "bot:" + token;
                                diag("bot token submitted");
                            }
                        } else if (loginRequested) {
                            openLogin(LoginActivity._PARAM_BOT_TOKEN);
                        }
                    } else if (loginRequested && !qrPending) {
                        // An explicit request always wins: even after a revoked
                        // session the user may choose to log in by number.
                        if (phoneSubmitRequested) {
                            phoneSubmitRequested = false;
                            sendPhoneIfKnown();
                        } else if (!sessionRevoked) {
                            openLogin(LoginActivity._PARAM_PHONE);
                        }
                    }
                    break;
                }

                case TdApi.AuthorizationStateWaitCode.CONSTRUCTOR:
                    closeQr();
                    // A revoked session must not drag the user into a code screen
                    // they never asked for; the QR flow is the way back.
                    if (!sessionRevoked && loginRequested && !sendCodeIfKnown()) {
                        openLogin(LoginActivity._PARAM_TCODE);
                    }
                    break;

                case TdApi.AuthorizationStateWaitEmailAddress.CONSTRUCTOR:
                    if (!sendEmailIfKnown()) openLogin(LoginActivity._PARAM_EMAIL);
                    break;

                case TdApi.AuthorizationStateWaitEmailCode.CONSTRUCTOR:
                    if (!sendEmailCodeIfKnown()) openLogin(LoginActivity._PARAM_EMAIL_CODE);
                    break;

                case TdApi.AuthorizationStateWaitPassword.CONSTRUCTOR:
                    closeQr();
                    if (!sessionRevoked && loginRequested && !sendPasswordIfKnown()) {
                        openLogin(LoginActivity._PARAM_PASSWORD);
                    }
                    break;

                case TdApi.AuthorizationStateWaitRegistration.CONSTRUCTOR:
                    logger.error("ttelegram: this account is not registered; sign in once from an official client");
                    break;

                case TdApi.AuthorizationStateWaitOtherDeviceConfirmation.CONSTRUCTOR: {
                    qrPending = true;
                    String link = ((TdApi.AuthorizationStateWaitOtherDeviceConfirmation) state).link;
                    openQr(link);
                    break;
                }

                case TdApi.AuthorizationStateLoggingOut.CONSTRUCTOR:
                case TdApi.AuthorizationStateClosing.CONSTRUCTOR:
                    ready = false;
                    break;

                case TdApi.AuthorizationStateClosed.CONSTRUCTOR:
                    ready = false;
                    // After a requested restart the client is already null and the
                    // new one is on its way; only an unexpected close needs work.
                    if (client != null && !restartPending) {
                        diag("TDLib closed unexpectedly, restarting the client");
                        restartClient();
                    }
                    break;

                case TdApi.AuthorizationStateReady.CONSTRUCTOR:
                    closeQr();
                    if (!ready) {
                        ready = true;
                        wasAuthorized = true;
                        sessionRevoked = false;
                        qrPending = false;
                        PreferencesHelper.setSessionRevoked(false);
                        // A working session means the code limit is irrelevant now.
                        PreferencesHelper.setFloodUntil(0);
                        loginRequested = false;
                        diag("authorised, ready to send");
                        LoginActivity.resetLoginSubmit();
                        if (startNoticePending && PreferencesHelper.existsChatId()) {
                            startNoticePending = false;
                            sendTextWithKeyboard("Такирус запущен", BotUi.mainKeyboard());
                        }
                        // Verify which account this is, drop a binding that belongs
                        // to another account, and wait for a pairing code or /start.
                        bindChatToAccount();
                    }
                    break;

                default:
                    break;
            }
        } catch (Exception e) {
            logger.error(e);
        }
    }

    private void sendTdlibParameters() {
        File base = new File(context.getFilesDir(), "tdlib");
        File db = new File(base, "db");
        File files = new File(base, "files");
        if (!db.exists()) db.mkdirs();
        if (!files.exists()) files.mkdirs();

        TdApi.SetTdlibParameters parameters = new TdApi.SetTdlibParameters();
        parameters.useTestDc = false;
        parameters.databaseDirectory = db.getAbsolutePath();
        parameters.filesDirectory = files.getAbsolutePath();

        parameters.useFileDatabase = true;
        parameters.useChatInfoDatabase = true;
        parameters.useMessageDatabase = true;
        parameters.useSecretChats = false;
        parameters.apiId = BuildConfig.TELEGRAM_API_ID;
        parameters.apiHash = BuildConfig.TELEGRAM_API_HASH;
        parameters.systemLanguageCode = "en";
        parameters.deviceModel = Build.MODEL == null ? "android" : Build.MODEL;
        parameters.systemVersion = Build.VERSION.RELEASE == null ? "android" : Build.VERSION.RELEASE;
        parameters.applicationVersion = "takirus";
        send(parameters, "setTdlibParameters");
        logger.info("ttelegram: TDLib parameters sent, apiId=" + BuildConfig.TELEGRAM_API_ID);
    }

    private boolean sendPhoneIfKnown() {
        String phone = PreferencesHelper.getPhoneNum();
        if (phone == null) return false;
        phone = normalizePhone(phone.trim());
        if (phone.isEmpty()) return false;
        if (("phone:" + phone).equals(lastSent)) return true;

        TdApi.SetAuthenticationPhoneNumber request = new TdApi.SetAuthenticationPhoneNumber();
        request.phoneNumber = phone;
        request.settings = null;
        lastSent = "phone:" + phone;
        send(request, "setPhoneNumber");
        diag("submitting phone " + mask(phone));
        return true;
    }

    private boolean sendCodeIfKnown() {
        String code = PreferencesHelper.code;
        if (code == null) return false;
        code = code.trim();
        if (code.isEmpty()) return false;
        if (("code:" + code).equals(lastSent)) return true;

        TdApi.CheckAuthenticationCode request = new TdApi.CheckAuthenticationCode();
        request.code = code;
        lastSent = "code:" + code;
        send(request, "checkCode");
        PreferencesHelper.code = "";
        diag("submitting login code");
        return true;
    }

    private boolean sendPasswordIfKnown() {
        String password = PreferencesHelper.pass;
        if (password == null) return false;
        password = password.trim();
        if (password.isEmpty()) return false;
        if (("pass:" + password).equals(lastSent)) return true;

        TdApi.CheckAuthenticationPassword request = new TdApi.CheckAuthenticationPassword();
        request.password = password;
        lastSent = "pass:" + password;
        send(request, "checkPassword");
        PreferencesHelper.pass = "";
        diag("submitting two-step password");
        return true;
    }

    private boolean sendEmailIfKnown() {
        String email = PreferencesHelper.getEmail();
        if (email == null) return false;
        email = email.trim();
        if (email.isEmpty()) return false;
        if (("email:" + email).equals(lastSent)) return true;

        TdApi.SetAuthenticationEmailAddress request = new TdApi.SetAuthenticationEmailAddress();
        request.emailAddress = email;
        lastSent = "email:" + email;
        send(request, "setEmailAddress");
        diag("submitting email " + email);
        return true;
    }

    private boolean sendEmailCodeIfKnown() {
        String code = PreferencesHelper.emailCode;
        if (code == null) return false;
        code = code.trim();
        if (code.isEmpty()) return false;
        if (("emailcode:" + code).equals(lastSent)) return true;

        TdApi.CheckAuthenticationEmailCode request = new TdApi.CheckAuthenticationEmailCode();
        request.code = new TdApi.EmailAddressAuthenticationCode(code);
        lastSent = "emailcode:" + code;
        send(request, "checkEmailCode");
        PreferencesHelper.emailCode = "";
        diag("submitting email code");
        return true;
    }

    /** Telegram expects E.164: "+" and digits only. */
    /** The number goes to Telegram exactly as the user typed it. */
    private String normalizePhone(String phone) {
        return phone == null ? "" : phone.trim();
    }

    private static String mask(String value) {
        if (value == null) return "null";
        if (value.length() <= 4) return "****";
        return value.substring(0, 2) + "***" + value.substring(value.length() - 2);
    }

    private void openLogin(final String mode) {
        if (mode.equals(loginShownFor)) return;
        loginShownFor = mode;
        diag("opening login screen " + mode);

        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                try {
                    LoginActivity.finishCurrent();
                    Intent intent = new Intent(context, LoginActivity.class);
                    intent.putExtra(LoginActivity._LOGIN_PARAM, mode);
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                    context.startActivity(intent);
                } catch (Exception e) {
                    logger.error(e);
                }
            }
        });
    }

    //endregion

    //region TDLib callbacks

    @Override
    public void onResult(TdApi.Object object) {
        if (object == null) return;

        try {
            switch (object.getConstructor()) {
                case TdApi.UpdateAuthorizationState.CONSTRUCTOR: {
                    TdApi.AuthorizationState state =
                            ((TdApi.UpdateAuthorizationState) object).authorizationState;
                    if (state != null && state.getConstructor() != stateConstructor()) {
                        lastSent = "";
                    }
                    authState = state;
                    diag("auth state: " + (state == null ? "null" : state.getClass().getSimpleName()));

                    // The code description belongs to the state change, not to every pump tick.
                    if (state != null
                            && state.getConstructor() == TdApi.AuthorizationStateWaitCode.CONSTRUCTOR) {
                        TdApi.AuthenticationCodeInfo info =
                                ((TdApi.AuthorizationStateWaitCode) state).codeInfo;
                        codeInfo = info;
                        if (info != null && info.type != null) {
                            diag("code type=" + info.type.getClass().getSimpleName()
                                    + ", next=" + (info.nextType == null
                                            ? "none" : info.nextType.getClass().getSimpleName()));
                        }
                        mainHandler.post(new Runnable() {
                            @Override public void run() { LoginActivity.refreshHint(); }
                        });
                    }
                    pump();
                    break;
                }

                case TdApi.UpdateNewCallbackQuery.CONSTRUCTOR: {
                    if (object != null) {
                        botUi.onCallback((TdApi.UpdateNewCallbackQuery) object);
                    }
                    break;
                }

                case TdApi.UpdateNewMessage.CONSTRUCTOR: {
                    lastUpdateAt = System.currentTimeMillis();
                    TdApi.Message message = ((TdApi.UpdateNewMessage) object).message;
                    if (message != null) onNewMessage(message);
                    break;
                }

                case TdApi.Error.CONSTRUCTOR:
                    logger.error("ttelegram: " + ((TdApi.Error) object).message);
                    break;

                case TdApi.User.CONSTRUCTOR:
                    lastPongAt = System.currentTimeMillis();
                    break;

                case TdApi.UpdateMessageSendSucceeded.CONSTRUCTOR:
                case TdApi.UpdateMessageSendFailed.CONSTRUCTOR: {
                    boolean succeeded =
                            object.getConstructor() == TdApi.UpdateMessageSendSucceeded.CONSTRUCTOR;
                    TdApi.Message message = succeeded
                            ? ((TdApi.UpdateMessageSendSucceeded) object).message
                            : ((TdApi.UpdateMessageSendFailed) object).message;
                    long temporaryId = succeeded
                            ? ((TdApi.UpdateMessageSendSucceeded) object).oldMessageId
                            : ((TdApi.UpdateMessageSendFailed) object).oldMessageId;

                    // sendMessage returns a temporary id; the update carries the
                    // final one in message.id and the temporary in oldMessageId.
                    File sent = pendingPhotoFiles.remove(temporaryId);
                    if (sent == null && message != null) sent = pendingPhotoFiles.remove(message.id);
                    if (sent != null) {
                        diag("photo " + (succeeded ? "delivered" : "failed") + " id=" + temporaryId);
                    }
                    if (sent != null && !sent.delete()) {
                        logger.warn("ttelegram: could not delete " + sent.getAbsolutePath());
                    }
                    break;
                }

                case TdApi.UpdateConnectionState.CONSTRUCTOR: {
                    TdApi.ConnectionState s = ((TdApi.UpdateConnectionState) object).state;
                    lastUpdateAt = System.currentTimeMillis();
                    diag("connection: " + (s == null ? "null" : s.getClass().getSimpleName()));
                    break;
                }

                default:
                    break;
            }
        } catch (Exception e) {
            logger.error(e);
        }
    }

    private int stateConstructor() {
        TdApi.AuthorizationState state = authState;
        return state == null ? 0 : state.getConstructor();
    }

    @Override
    public void onException(Throwable e) {
        logger.error(e);
    }

    private void onNewMessage(TdApi.Message message) {
        if (message.isOutgoing) return;
        if (!(message.content instanceof TdApi.MessageText)) return;

        String text = ((TdApi.MessageText) message.content).text.text;
        if (text == null || text.trim().isEmpty()) return;
        text = text.trim();

        // Until a chat is bound, the only accepted message is the pairing code.
        // Every other chat is ignored, so a stranger cannot drive the detector.
        if (!PreferencesHelper.existsChatId()) {
            if (PreferencesHelper.getBotMode()) {
                String lower = text.toLowerCase(java.util.Locale.US);
                if (lower.equals("/start") || lower.startsWith("/start ") || lower.startsWith("/start@")) {
                    PreferencesHelper.SetChatId(message.chatId);
                    diag("bot chat bound by /start: " + message.chatId);
                    mainHandler.post(new Runnable() {
                        @Override public void run() { LoginActivity.finishCurrent(); }
                    });
                    sendTextWithKeyboard(PAIRING_WELCOME, BotUi.mainKeyboard());
                    flushStartNotice();
                } else {
                    diag("bot: ignored message from unbound chat " + message.chatId);
                }
                return;
            }

            if (pairingCode.isEmpty()) startPairing();
            if (text.equals(pairingCode)) {
                PreferencesHelper.SetChatId(message.chatId);
                diag("chat bound: " + message.chatId);
                mainHandler.post(new Runnable() {
                    @Override public void run() { LoginActivity.finishCurrent(); }
                });
                sendTextWithKeyboard(PAIRING_WELCOME, BotUi.mainKeyboard());
            }
            return;
        }

        if (message.chatId != PreferencesHelper.getChatId()) {
            logger.warn("ttelegram: ignored message from foreign chat " + message.chatId);
            return;
        }

        if (botUi.onText(text)) return;

        boolean handled = CommandBus.dispatch(text, responder);
        if (!handled) {
            SendMessage(MessageFactory.GetMessageSendText(
                    "unknown command. send help for the full list"));
        }
        if (receiver != null) {
            receiver.OnReceiveMessage(MessageFactory.GetMessageSendText(text));
        }
    }

    /** Queued until the account is ready, then delivered once. */
    private boolean startNoticePending;

    /** Sends the queued start message once a chat exists. */
    private void flushStartNotice() {
        if (!startNoticePending || !PreferencesHelper.existsChatId()) return;
        startNoticePending = false;
        diag("start notice flushed after binding");
        sendTextWithKeyboard("Такирус запущен", BotUi.mainKeyboard());
    }

    /**
     * Tells the chat that the app has just started. Called from the service, which
     * may run long before TDLib authorises, so the notice is queued and sent as
     * soon as the client becomes ready.
     */
    public void sendAppStarted() {
        if (ready && PreferencesHelper.existsChatId()) {
            diag("start notice sent to the chat");
            sendTextWithKeyboard("Такирус запущен", BotUi.mainKeyboard());
            return;
        }
        diag("start notice queued: ready=" + ready
                + ", bound=" + PreferencesHelper.existsChatId());
        startNoticePending = true;
    }

    /**
     * Runs a command coming from the scheduler. It goes through the same bus and
     * the same responder as a message from the bound chat, so the answer lands in
     * the chat exactly as if the user had sent it.
     */
    public int runScheduled(String text) {
        if (text == null || text.trim().isEmpty()) return RESULT_NOT_READY;
        if (!ready) {
            diag("scheduled skipped, not authorised: " + text);
            return RESULT_NOT_READY;
        }
        boolean handled = CommandBus.dispatch(text, responder);
        diag("scheduled command " + (handled ? "executed" : "not understood") + ": " + text);
        return handled ? RESULT_EXECUTED : RESULT_UNKNOWN;
    }

    /** The transport is not authorised yet, the scheduler should try again later. */
    public static final int RESULT_NOT_READY = 0;
    public static final int RESULT_EXECUTED = 1;
    public static final int RESULT_UNKNOWN = 2;

    private final CommandBus.Responder responder = new CommandBus.Responder() {
        @Override
        public void sendText(String text) {
            if (text != null) SendMessage(MessageFactory.GetMessageSendText(text));
        }

        @Override
        public void sendPhoto(byte[] jpg, String caption) {
            if (jpg != null && jpg.length > 0)
                SendMessage(MessageFactory.GetMessageSendPhoto(jpg, caption == null ? "" : caption));
        }

        @Override
        public void sendFile(String path, String caption) {
            if (path != null && !path.isEmpty())
                SendMessage(MessageFactory.GetMessageSendFile(path, caption == null ? "" : caption));
        }
    };

    //endregion

    //region ITransport

    @Override
    public void SendMessage(IMessageSend msg) {
        if (msg == null) return;
        if (!ready) {
            logger.warn("ttelegram: not authorised yet, message dropped");
            return;
        }

        long chatId = PreferencesHelper.getChatId();
        if (chatId == 0) {
            logger.warn("ttelegram: no chat id yet, message dropped");
            return;
        }

        if (msg instanceof IMessageSendText) sendText(chatId, (IMessageSendText) msg);
        else if (msg instanceof IMessageSendPhoto) sendPhoto(chatId, (IMessageSendPhoto) msg);
        else if (msg instanceof IMessageSendFile) sendDocument(chatId, (IMessageSendFile) msg);
    }

    //region buttons

    /** Sends a text message with a reply or inline keyboard. */
    public void sendTextWithKeyboard(String text, TdApi.ReplyMarkup markup) {
        SendMessage(MessageFactory.GetMessageSendText(text == null ? "" : text, markup));
    }

    /** Plain text without any keyboard. */
    public void sendPlainText(String text) {
        sendTextWithKeyboard(text, null);
    }

    /** Replaces the text and the keyboard of an existing panel message. */
    public void editPanel(long chatId, long messageId, String text, TdApi.ReplyMarkup markup) {
        Client c = client;
        if (c == null) return;

        try {
            TdApi.InputMessageText content = new TdApi.InputMessageText();
            content.text = new TdApi.FormattedText(text == null ? "" : text, null);
            content.clearDraft = false;
            c.send(new TdApi.EditMessageText(chatId, messageId, markup, content),
                    new Client.ResultHandler() {
                        @Override public void onResult(TdApi.Object object) {
                            if (object != null
                                    && object.getConstructor() == TdApi.Error.CONSTRUCTOR) {
                                diag("editPanel failed: " + ((TdApi.Error) object).message);
                            }
                        }
                    });
        } catch (Exception e) {
            logger.error(e);
        }
    }

    /** Answers a button press, so the client stops the loading spinner. */
    public void answerCallback(long chatId, long messageId, String text) {
        Client c = client;
        if (c == null) return;
        try {
            byte[] data = (text == null ? "" : text)
                    .getBytes(java.nio.charset.StandardCharsets.UTF_8);
            c.send(new TdApi.GetCallbackQueryAnswer(chatId, messageId,
                    new TdApi.CallbackQueryPayloadData(data)), null);
        } catch (Exception e) {
            logger.error(e);
        }
    }

    /** Runs a command exactly as if the user had typed it in the chat. */
    public void runUiCommand(String text) {
        if (text == null || text.trim().isEmpty()) return;
        if (!ready) {
            diag("ui command skipped, not authorised: " + text);
            return;
        }
        boolean handled = CommandBus.dispatch(text, responder);
        diag("ui command " + (handled ? "executed" : "not understood") + ": " + text);
    }

    /** Buttons work only for the chat that was bound by /start. */
    public boolean isBoundChat(long chatId) {
        return PreferencesHelper.existsChatId() && chatId == PreferencesHelper.getChatId();
    }

    /** "Проверить все" in the proxy panel. */
    public void checkAllProxies() {
        for (ProxyEntry entry : ProxySettings.getEntries()) {
            pingEntry(entry, null);
        }
    }

    /** Makes the proxy with the given index active and applies the list. */
    public void activateProxyAt(int index) {
        java.util.List<ProxyEntry> entries = ProxySettings.getEntries();
        if (index < 0 || index >= entries.size()) return;
        ProxySettings.setActive(entries.get(index).id);
        if (!ProxySettings.isEnabled()) ProxySettings.setEnabled(true);
        applyProxyFromPreferences();
    }

    //endregion
    private void sendText(long chatId, IMessageSendText msg) {
        String text = msg.GetText();
        if (text == null) text = "";

        TdApi.InputMessageText content = new TdApi.InputMessageText();
        content.text = new TdApi.FormattedText(text, null);
        content.clearDraft = false;

        TdApi.ReplyMarkup markup = null;
        if (msg instanceof com.takirus.framework.interfaces.IMessageSendTextKeyboard) {
            Object raw = ((com.takirus.framework.interfaces.IMessageSendTextKeyboard) msg)
                    .GetReplyMarkup();
            if (raw instanceof TdApi.ReplyMarkup) markup = (TdApi.ReplyMarkup) raw;
        }

        TdApi.SendMessage request = new TdApi.SendMessage();
        request.chatId = chatId;
        request.options = null; // default send options
        request.replyMarkup = markup;
        request.inputMessageContent = content;
        send(request, "sendText");
    }

    private void sendPhoto(long chatId, IMessageSendPhoto msg) {
        byte[] raw = msg.GetRaw();
        if (raw == null || raw.length == 0) {
            logger.error("ttelegram: empty photo payload");
            return;
        }

        try {
            File dir = new File(context.getCacheDir(), "ttm");
            if (!dir.exists() && !dir.mkdirs()) {
                logger.error("ttelegram: cannot create cache dir for photos");
                return;
            }
            File file = new File(dir, "photo_" + System.currentTimeMillis() + ".jpg");
            try (FileOutputStream out = new FileOutputStream(file)) {
                out.write(raw);
            }

            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(raw, 0, raw.length, bounds);

            TdApi.InputPhoto photo = new TdApi.InputPhoto();
            photo.photo = new TdApi.InputFileLocal(file.getAbsolutePath());
            // inputPhoto requires positive dimensions; a JPEG we just wrote must
            // decode, but never send 0x0 if it does not.
            photo.width = Math.max(1, bounds.outWidth);
            photo.height = Math.max(1, bounds.outHeight);

            TdApi.InputMessagePhoto content = new TdApi.InputMessagePhoto();
            content.photo = photo;
            String caption = msg.GetDescription();
            content.caption = (caption == null || caption.isEmpty())
                    ? null
                    : new TdApi.FormattedText(caption, null);

            TdApi.SendMessage request = new TdApi.SendMessage();
            request.chatId = chatId;
            request.options = null;
            request.inputMessageContent = content;
            sendAndDelete(request, file);
        } catch (Exception e) {
            logger.error(e);
        }
    }

    /**
     * Sends a photo and removes the temporary file in any case: frames live only
     * until the chat confirms delivery.
     */
    private void sendAndDelete(TdApi.Function query, final File file) {
        Client c = client;
        if (c == null) {
            file.delete();
            return;
        }
        try {
            c.send(query, new Client.ResultHandler() {
                @Override
                public void onResult(TdApi.Object object) {
                    if (object != null && object.getConstructor() == TdApi.Message.CONSTRUCTOR) {
                        // The message exists, but the file is still being uploaded:
                        // deleting it here would abort the upload.
                        pendingPhotoFiles.put(((TdApi.Message) object).id, file);
                        diag("photo queued id=" + ((TdApi.Message) object).id);
                        return;
                    }
                    if (object != null && object.getConstructor() == TdApi.Error.CONSTRUCTOR) {
                        TdApi.Error error = (TdApi.Error) object;
                        diag("sendPhoto failed: " + error.code + " " + error.message);
                        file.delete();
                    }
                }
            });
        } catch (Exception e) {
            logger.error(e);
            file.delete();
        }
    }

    /** Uploads a file from disk as a document; the file itself is left in place. */
    private void sendDocument(long chatId, IMessageSendFile msg) {
        String path = msg.GetFile();
        if (path == null || path.isEmpty()) return;

        File file = new File(path);
        if (!file.exists()) {
            diag("sendDocument: missing " + path);
            return;
        }

        TdApi.InputDocument document = new TdApi.InputDocument();
        document.document = new TdApi.InputFileLocal(path);

        TdApi.InputMessageDocument content = new TdApi.InputMessageDocument();
        content.document = document;
        String caption = msg.GetDescription();
        content.caption = (caption == null || caption.isEmpty())
                ? null
                : new TdApi.FormattedText(caption, null);

        TdApi.SendMessage request = new TdApi.SendMessage();
        request.chatId = chatId;
        request.options = null;
        request.inputMessageContent = content;
        send(request, "sendDocument");
    }

    private void send(TdApi.Function query, final String tag) {
        Client c = client;
        if (c == null) return;

        try {
            c.send(query, new Client.ResultHandler() {
                @Override
                public void onResult(TdApi.Object object) {
                    if (object != null && object.getConstructor() == TdApi.Error.CONSTRUCTOR) {
                        TdApi.Error error = (TdApi.Error) object;
                        diag(tag + " failed: " + error.code + " " + error.message);

                        if ("checkBotToken".equals(tag)) {
                            // Telegram answered: the token is wrong. Keep it out of
                            // the retry loop and let the user paste another one.
                            botTokenRejected = true;
                            PreferencesHelper.setBotToken("");
                            diag("bot token rejected: " + error.code + " " + error.message);
                            LoginActivity.resetLoginSubmit();
                            mainHandler.post(new Runnable() {
                                @Override public void run() {
                                    android.widget.Toast.makeText(context,
                                            com.takirus.ttelegram.R.string.ttm_bot_token_invalid,
                                            android.widget.Toast.LENGTH_LONG).show();
                                }
                            });
                            return;
                        }

                        if (error.code == 429) {
                            rememberFloodWait(error.message);
                            LoginActivity.showError(floodMessage());
                        } else {
                            LoginActivity.showError(error.code + " " + error.message);
                        }
                        // A rejected phone/code/password must be re-enterable.
                        lastSent = "";
                    }
                }
            });
        } catch (Exception e) {
            logger.error(e);
        }
    }

    //endregion
}
