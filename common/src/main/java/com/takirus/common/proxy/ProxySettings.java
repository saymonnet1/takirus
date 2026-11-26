package com.takirus.common.proxy;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Proxy configuration shared by the transports: a list of servers (MTProto,
 * SOCKS5 and web/HTTP), one active entry, a global on/off switch and the
 * auto-switch settings.
 *
 * It lives in :common because the settings screen, the transport and the remote
 * commands must all see one state, and the change notification is here too.
 */
public final class ProxySettings {

    public static final String TYPE_MTPROTO = ProxyEntry.TYPE_MTPROTO;
    public static final String TYPE_SOCKS5 = ProxyEntry.TYPE_SOCKS5;
    public static final String TYPE_HTTP = ProxyEntry.TYPE_HTTP;

    private static final String PREFS = "proxy.preference";
    private static final String KEY_ENABLED = "PROXY_ENABLED";
    private static final String KEY_ENTRIES = "PROXY_ENTRIES";
    private static final String KEY_ACTIVE = "PROXY_ACTIVE_ID";
    private static final String KEY_AUTO = "PROXY_AUTO_SWITCH";
    private static final String KEY_AUTO_SEC = "PROXY_AUTO_SWITCH_SEC";

    /** Legacy single-proxy keys, migrated into the list once. */
    private static final String KEY_TYPE = "PROXY_TYPE";
    private static final String KEY_HOST = "PROXY_HOST";
    private static final String KEY_PORT = "PROXY_PORT";
    private static final String KEY_SECRET = "PROXY_SECRET";
    private static final String KEY_USER = "PROXY_USER";
    private static final String KEY_PASS = "PROXY_PASS";
    private static final String KEY_MIGRATED = "PROXY_LIST_MIGRATED";

    /** Notified when anything changes, so the transport and the UI re-read it. */
    public interface Listener {
        void onProxyChanged();
    }

    private static final List<Listener> LISTENERS = new CopyOnWriteArrayList<>();
    private static SharedPreferences prefs;
    private static final List<ProxyEntry> ENTRIES = new ArrayList<>();

    private ProxySettings() { }

    public static synchronized void init(Context context) {
        if (prefs != null || context == null) return;
        prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        load();
        migrateLegacy();
    }

    //region storage

    private static void load() {
        ENTRIES.clear();
        String raw = prefs.getString(KEY_ENTRIES, "");
        if (raw != null && !raw.isEmpty()) {
            try {
                JSONArray array = new JSONArray(raw);
                for (int i = 0; i < array.length(); i++) {
                    ENTRIES.add(ProxyEntry.fromJson(array.getJSONObject(i)));
                }
            } catch (Exception ignored) { }
        }
    }

    private static void save() {
        JSONArray array = new JSONArray();
        for (ProxyEntry entry : ENTRIES) {
            try {
                array.put(entry.toJson());
            } catch (Exception ignored) { }
        }
        prefs.edit().putString(KEY_ENTRIES, array.toString()).apply();
    }

    /** The old single proxy becomes the first entry of the list. */
    private static void migrateLegacy() {
        if (prefs.getBoolean(KEY_MIGRATED, false)) return;
        prefs.edit().putBoolean(KEY_MIGRATED, true).apply();
        if (!ENTRIES.isEmpty()) return;

        String host = prefs.getString(KEY_HOST, "");
        int port = prefs.getInt(KEY_PORT, 0);
        if (host == null || host.isEmpty() || port <= 0) return;

        ProxyEntry entry = new ProxyEntry();
        entry.type = prefs.getString(KEY_TYPE, TYPE_MTPROTO);
        entry.host = host;
        entry.port = port;
        entry.secret = prefs.getString(KEY_SECRET, "");
        entry.user = prefs.getString(KEY_USER, "");
        entry.pass = prefs.getString(KEY_PASS, "");
        ENTRIES.add(entry);
        prefs.edit().putString(KEY_ACTIVE, entry.id).apply();
        save();
    }

    //endregion

    //region list

    public static synchronized List<ProxyEntry> getEntries() {
        List<ProxyEntry> copy = new ArrayList<>();
        for (ProxyEntry entry : ENTRIES) copy.add(entry.copy());
        return copy;
    }

    public static synchronized ProxyEntry getEntry(String id) {
        for (ProxyEntry entry : ENTRIES) {
            if (entry.id != null && entry.id.equals(id)) return entry.copy();
        }
        return null;
    }

    /** Adds the entry (or replaces the one with the same id) and returns its id. */
    public static synchronized String saveEntry(ProxyEntry entry) {
        if (entry == null || !entry.isValid()) return null;
        if (entry.id == null) entry.id = new ProxyEntry().id;

        boolean replaced = false;
        for (int i = 0; i < ENTRIES.size(); i++) {
            if (entry.id.equals(ENTRIES.get(i).id)) {
                ENTRIES.set(i, entry);
                replaced = true;
                break;
            }
        }
        if (!replaced) ENTRIES.add(entry);
        save();
        notifyChanged();
        return entry.id;
    }

    public static synchronized void removeEntry(String id) {
        for (int i = 0; i < ENTRIES.size(); i++) {
            if (ENTRIES.get(i).id.equals(id)) {
                ENTRIES.remove(i);
                break;
            }
        }
        if (id != null && id.equals(getActiveId())) {
            prefs.edit().putString(KEY_ACTIVE, ENTRIES.isEmpty() ? "" : ENTRIES.get(0).id).apply();
        }
        save();
        notifyChanged();
    }

    public static synchronized String getActiveId() {
        return prefs.getString(KEY_ACTIVE, "");
    }

    public static synchronized ProxyEntry getActive() {
        String id = getActiveId();
        for (ProxyEntry entry : ENTRIES) {
            if (entry.id.equals(id)) return entry.copy();
        }
        return ENTRIES.isEmpty() ? null : ENTRIES.get(0).copy();
    }

    public static synchronized void setActive(String id) {
        prefs.edit().putString(KEY_ACTIVE, id == null ? "" : id).apply();
        notifyChanged();
    }

    /** Records the result of a reachability check for the list UI. */
    public static synchronized void setPingResult(String id, boolean ok, long pingMs) {
        for (ProxyEntry entry : ENTRIES) {
            if (entry.id.equals(id)) {
                entry.lastOk = ok;
                entry.lastPingMs = pingMs;
                entry.lastCheckedAt = System.currentTimeMillis();
                break;
            }
        }
        // Deliberately no notifyChanged(): pings happen every few seconds and the
        // listener would re-apply every proxy each time. The UI refreshes on tick.
    }

    //endregion

    //region switches

    public static boolean isEnabled() {
        return prefs != null && prefs.getBoolean(KEY_ENABLED, false);
    }

    public static void setEnabled(boolean enabled) {
        if (prefs == null) return;
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply();
        notifyChanged();
    }

    public static boolean isAutoSwitch() {
        return prefs != null && prefs.getBoolean(KEY_AUTO, true);
    }

    public static void setAutoSwitch(boolean enabled) {
        if (prefs == null) return;
        prefs.edit().putBoolean(KEY_AUTO, enabled).apply();
        notifyChanged();
    }

    public static int getAutoSwitchSeconds() {
        return prefs == null ? 10 : prefs.getInt(KEY_AUTO_SEC, 10);
    }

    public static void setAutoSwitchSeconds(int seconds) {
        if (prefs == null) return;
        prefs.edit().putInt(KEY_AUTO_SEC, Math.max(5, seconds)).apply();
        notifyChanged();
    }

    //endregion

    //region legacy single-proxy accessors

    public static boolean isConfigured() {
        ProxyEntry entry = getActive();
        return entry != null && entry.isValid();
    }

    public static String getType() {
        ProxyEntry entry = getActive();
        return entry == null ? TYPE_MTPROTO : entry.type;
    }

    public static String getHost() {
        ProxyEntry entry = getActive();
        return entry == null ? "" : entry.host;
    }

    public static int getPort() {
        ProxyEntry entry = getActive();
        return entry == null ? 443 : entry.port;
    }

    public static String getSecret() {
        ProxyEntry entry = getActive();
        return entry == null ? "" : entry.secret;
    }

    public static String getUser() {
        ProxyEntry entry = getActive();
        return entry == null ? "" : entry.user;
    }

    public static String getPass() {
        ProxyEntry entry = getActive();
        return entry == null ? "" : entry.pass;
    }

    /** Updates the active entry (creating one when the list is empty). */
    public static synchronized void updateActive(String type, String host, int port,
                                                 String secret, String user, String pass) {
        if (prefs == null) return;
        ProxyEntry entry = getActive();
        if (entry == null) entry = new ProxyEntry();
        if (type != null) entry.type = type;
        if (host != null) entry.host = host.trim();
        if (port > 0) entry.port = port;
        if (secret != null) entry.secret = secret.trim();
        if (user != null) entry.user = user.trim();
        if (pass != null) entry.pass = pass.trim();

        saveEntry(entry);
        prefs.edit().putString(KEY_ACTIVE, entry.id).apply();
    }

    public static void setType(String type) { updateActive(type, null, -1, null, null, null); }
    public static void setHost(String host) { updateActive(null, host, -1, null, null, null); }
    public static void setPort(int port) { updateActive(null, null, port, null, null, null); }
    public static void setSecret(String secret) { updateActive(null, null, -1, secret, null, null); }
    public static void setUser(String user) { updateActive(null, null, -1, null, user, null); }
    public static void setPass(String pass) { updateActive(null, null, -1, null, null, pass); }

    /** Human readable state, used by "get proxy", the dashboard and notifications. */
    public static String describe() {
        if (!isEnabled()) return "off";
        ProxyEntry entry = getActive();
        if (entry == null || !entry.isValid()) return "on, but the list is empty";

        String where = entry.host + ":" + entry.port;
        return "on (" + entry.type + " " + where + ")";
    }

    //endregion

    //region link parsing

    /** Matches t.me/proxy, tg://proxy and the socks variants. */
    private static final Pattern LINK = Pattern.compile(
            "(?:https?://)?(?:t\\.me|telegram\\.me|tg://)(?:/)?(proxy|socks)\\?");

    private static final Pattern ARG = Pattern.compile("([a-zA-Z]+)=([^&\\s]+)");

    /**
     * Applies a proxy link found in the text, e.g.
     *   https://t.me/proxy?server=1.2.3.4&port=443&secret=dd0123...
     * The entry is added to the list and made active; the switch is turned on.
     */
    public static boolean applyLink(String text) {
        if (text == null || prefs == null) return false;

        if (applyUrlLink(text.trim())) return true;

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

        ProxyEntry entry = new ProxyEntry();
        entry.type = socks ? TYPE_SOCKS5 : TYPE_MTPROTO;
        entry.host = host.trim();
        entry.port = port;
        entry.secret = secret == null ? "" : secret.trim();
        entry.user = user == null ? "" : user.trim();
        entry.pass = pass == null ? "" : pass.trim();

        saveEntry(entry);
        prefs.edit()
                .putString(KEY_ACTIVE, entry.id)
                .putBoolean(KEY_ENABLED, true)
                .apply();
        notifyChanged();
        return true;
    }
    /** socks5://user:pass@host:port and http://host:port also work in "add proxy". */
    private static final Pattern URL_LINK = Pattern.compile(
            "^(socks5|socks|http|https|mtproto)://(?:([^:@/\\s]+):([^@/\\s]*)@)?([^:/\\s]+):(\\d{1,5})/?$",
            Pattern.CASE_INSENSITIVE);

    private static boolean applyUrlLink(String text) {
        Matcher link = URL_LINK.matcher(text);
        if (!link.matches()) return false;

        String scheme = link.group(1).toLowerCase(java.util.Locale.US);
        String host = link.group(4);
        int port;
        try { port = Integer.parseInt(link.group(5)); } catch (Exception e) { return false; }
        if (host == null || host.isEmpty() || port <= 0) return false;

        ProxyEntry entry = new ProxyEntry();
        entry.type = scheme.startsWith("socks") ? TYPE_SOCKS5
                : ("mtproto".equals(scheme) ? TYPE_MTPROTO : TYPE_HTTP);
        entry.host = host.trim();
        entry.port = port;
        entry.user = link.group(2) == null ? "" : link.group(2).trim();
        entry.pass = link.group(3) == null ? "" : link.group(3).trim();

        saveEntry(entry);
        prefs.edit()
                .putString(KEY_ACTIVE, entry.id)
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
