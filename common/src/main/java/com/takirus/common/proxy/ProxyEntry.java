package com.takirus.common.proxy;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.UUID;

/**
 * One proxy server: MTProto, SOCKS5 or a web (HTTP) proxy.
 *
 * Telegram accepts all three, so the app keeps a list of them and switches
 * between the ones that answer, instead of forcing the user to retype the single
 * server every time it dies.
 */
public class ProxyEntry {

    public static final String TYPE_MTPROTO = "mtproto";
    public static final String TYPE_SOCKS5 = "socks5";
    public static final String TYPE_HTTP = "http";

    public String id;
    public String type;
    public String host;
    public int port;
    public String secret;
    public String user;
    public String pass;

    /** Last check: true reachable, false not, null never checked. */
    public Boolean lastOk;
    /** Round trip in milliseconds, 0 when unknown. */
    public long lastPingMs;
    public long lastCheckedAt;

    public ProxyEntry() {
        id = UUID.randomUUID().toString();
        type = TYPE_MTPROTO;
        port = 443;
    }

    public ProxyEntry(String type, String host, int port) {
        this();
        this.type = type;
        this.host = host;
        this.port = port;
    }

    public boolean isValid() {
        return host != null && !host.trim().isEmpty() && port > 0;
    }

    /** "mtproto 146.185.210.177:8443" — compact, used in lists and summaries. */
    public String title() {
        return type + " " + host + ":" + port;
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("type", type);
        o.put("host", host == null ? "" : host);
        o.put("port", port);
        o.put("secret", secret == null ? "" : secret);
        o.put("user", user == null ? "" : user);
        o.put("pass", pass == null ? "" : pass);
        return o;
    }

    public static ProxyEntry fromJson(JSONObject o) throws JSONException {
        ProxyEntry e = new ProxyEntry();
        e.id = o.optString("id", e.id);
        e.type = o.optString("type", TYPE_MTPROTO);
        e.host = o.optString("host", "");
        e.port = o.optInt("port", 443);
        e.secret = o.optString("secret", "");
        e.user = o.optString("user", "");
        e.pass = o.optString("pass", "");
        return e;
    }

    public ProxyEntry copy() {
        ProxyEntry e = new ProxyEntry();
        e.id = id;
        e.type = type;
        e.host = host;
        e.port = port;
        e.secret = secret;
        e.user = user;
        e.pass = pass;
        e.lastOk = lastOk;
        e.lastPingMs = lastPingMs;
        e.lastCheckedAt = lastCheckedAt;
        return e;
    }

    public static String typeLabel(String type) {
        if (TYPE_SOCKS5.equals(type)) return "SOCKS5";
        if (TYPE_HTTP.equals(type)) return "HTTP";
        return "MTProto";
    }
}
