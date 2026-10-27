package delta2.system.common.proxy;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Proxy configuration shared by the transports.
 *
 * It lives in :common because two modules own different halves of the story:
 * ttelegram delivers Telegram traffic through the proxy, while ttelephony can
 * switch it on or off remotely and can be configured by an SMS with a proxy
 * link. Both must see one state, so the storage and the change notification
 * are here.
 */
public final class ProxySettings {

    public static final String TYPE_MTPROTO = "mtproto";
    public static final String TYPE_SOCKS5 = "socks5";

    private static final String PREFS = "proxy.preference";
    private static final String KEY_ENABLED = "PROXY_ENABLED";
    private static final String KEY_TYPE = "PROXY_TYPE";
    private static final String KEY_HOST = "PROXY_HOST";
    private static final String KEY_PORT = "PROXY_PORT";
    private static final String KEY_SECRET = "PROXY_SECRET";
    private static final String KEY_USER = "PROXY_USER";
    private static final String KEY_PASS = "PROXY_PASS";

    /** Notified when any of the settings change, so the transport re-applies them. */
    public interface Listener {
        void onProxyChanged();
    }

    private static final List<Listener> LISTENERS = new CopyOnWriteArrayList<>();
    private static SharedPreferences prefs;

    private ProxySettings() { }

    public static void init(Context context) {
        if (prefs != null || context == null) return;
        prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static SharedPreferences p() {
        return prefs;
    }

    public static boolean isEnabled() {
        return p() != null && p().getBoolean(KEY_ENABLED, false);
    }

    public static void setEnabled(boolean enabled) {
        if (p() == null) return;
        p().edit().putBoolean(KEY_ENABLED, enabled).apply();
        notifyChanged();
    }

    public static String getType() {
        return p() == null ? TYPE_MTPROTO : p().getString(KEY_TYPE, TYPE_MTPROTO);
    }

    public static void setType(String type) {
        if (p() == null) return;
        p().edit().putString(KEY_TYPE, type == null ? TYPE_MTPROTO : type).apply();
        notifyChanged();
    }

    public static String getHost() {
        return p() == null ? "" : p().getString(KEY_HOST, "");
    }

    public static void setHost(String host) {
        if (p() == null) return;
        p().edit().putString(KEY_HOST, host == null ? "" : host.trim()).apply();
        notifyChanged();
    }

    public static int getPort() {
        return p() == null ? 443 : p().getInt(KEY_PORT, 443);
    }

    public static void setPort(int port) {
        if (p() == null) return;
        p().edit().putInt(KEY_PORT, port).apply();
        notifyChanged();
    }

    public static String getSecret() {
        return p() == null ? "" : p().getString(KEY_SECRET, "");
    }

    public static void setSecret(String secret) {
        if (p() == null) return;
        p().edit().putString(KEY_SECRET, secret == null ? "" : secret.trim()).apply();
        notifyChanged();
    }

    public static String getUser() {
        return p() == null ? "" : p().getString(KEY_USER, "");
    }

    public static void setUser(String user) {
        if (p() == null) return;
        p().edit().putString(KEY_USER, user == null ? "" : user.trim()).apply();
        notifyChanged();
    }

    public static String getPass() {
        return p() == null ? "" : p().getString(KEY_PASS, "");
    }

    public static void setPass(String pass) {
        if (p() == null) return;
        p().edit().putString(KEY_PASS, pass == null ? "" : pass.trim()).apply();
        notifyChanged();
    }

    public static boolean isConfigured() {
        return !getHost().isEmpty() && getPort() > 0;
    }

    /** Human readable state, used by "get proxy" and by notifications. */
    public static String describe() {
        if (!isEnabled()) return "off";
        if (!isConfigured()) return "on, but host/port are empty";

        String where = getHost() + ":" + getPort();
        if (TYPE_SOCKS5.equalsIgnoreCase(getType())) {
            return "on (socks5 " + where + ")";
        }
        return "on (mtproto " + where + ")";
    }

    //region link parsing

    /** Matches both t.me/proxy and tg://proxy links, plus the socks variants. */
    private static final Pattern LINK = Pattern.compile(
            "(?:https?://)?(?:t\\.me|telegram\\.me|tg://)(?:/)?(proxy|socks)\\?");

    private static final Pattern ARG = Pattern.compile("([a-zA-Z]+)=([^&\\s]+)");

    /**
     * Applies a proxy link found in the text, e.g.
     *   https://t.me/proxy?server=1.2.3.4&port=443&secret=dd0123...
     *
     * @return true when a link was found and the settings were updated.
     */
    public static boolean applyLink(String text) {
        if (text == null || p() == null) return false;

        Matcher link = LINK.matcher(text);
        if (!link.find()) return false;

        String kind = link.group(1);

        String host = null;
        int port = 0;
        String secret = null;
        String user = null;
        String pass = null;

        Matcher args = ARG.matcher(text.substring(link.end() - 1));
        while (args.find()) {
            String key = args.group(1).toLowerCase(java.util.Locale.US);
            String value = args.group(2);
            if ("server".equals(key) || "host".equals(key)) host = value;
            else if ("port".equals(key)) {
                try { port = Integer.parseInt(value); } catch (Exception ignored) { }
            }
            else if ("secret".equals(key)) secret = value;
            else if ("user".equals(key)) user = value;
            else if ("pass".equals(key) || "password".equals(key)) pass = value;
        }

        if (host == null || host.isEmpty() || port <= 0) return false;

        boolean socks = "socks".equalsIgnoreCase(kind) || (secret == null && user != null);

        p().edit()
                .putString(KEY_HOST, host.trim())
                .putInt(KEY_PORT, port)
                .putString(KEY_TYPE, socks ? TYPE_SOCKS5 : TYPE_MTPROTO)
                .putString(KEY_SECRET, secret == null ? "" : secret.trim())
                .putString(KEY_USER, user == null ? "" : user.trim())
                .putString(KEY_PASS, pass == null ? "" : pass.trim())
                .putBoolean(KEY_ENABLED, true)
                .apply();

        notifyChanged();
        return true;
    }
    //endregion

    //region listeners
    public static void addListener(Listener listener) {
        if (listener != null && !LISTENERS.contains(listener)) LISTENERS.add(listener);
    }

    public static void removeListener(Listener listener) {
        if (listener != null) LISTENERS.remove(listener);
    }

    public static void notifyChanged() {
        for (Listener listener : LISTENERS) {
            try {
                listener.onProxyChanged();
            } catch (Exception ignored) {
                // One broken listener must not stop the others.
            }
        }
    }
    //endregion
}
