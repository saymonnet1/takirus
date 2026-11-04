package com.takirus.app.schedule;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.UUID;

/** One command that runs on a repeating schedule. */
public class ScheduledTask {

    public String id;
    /** The command text that is passed to the CommandBus, e.g. "photo". */
    public String command;
    /** Repeat interval in milliseconds. */
    public long intervalMs;
    /** When the schedule begins; may be in the past. */
    public long startAt;
    /** The next moment the command should run. */
    public long nextAt;

    public ScheduledTask() {
        id = UUID.randomUUID().toString();
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("command", command);
        o.put("interval", intervalMs);
        o.put("start", startAt);
        o.put("next", nextAt);
        return o;
    }

    public static ScheduledTask fromJson(JSONObject o) throws JSONException {
        ScheduledTask t = new ScheduledTask();
        t.id = o.optString("id", t.id);
        t.command = o.optString("command", "");
        t.intervalMs = o.optLong("interval", 0);
        t.startAt = o.optLong("start", 0);
        t.nextAt = o.optLong("next", 0);
        return t;
    }

    /** "5 мин", "1 ч 30 мин", "2 д 3 ч 10 мин". */
    public String intervalText() {
        long minutes = intervalMs / 60000L;
        long days = minutes / (24 * 60);
        long hours = (minutes % (24 * 60)) / 60;
        long mins = minutes % 60;

        StringBuilder sb = new StringBuilder();
        if (days > 0) sb.append(days).append(" д ");
        if (hours > 0) sb.append(hours).append(" ч ");
        if (mins > 0 || sb.length() == 0) sb.append(mins).append(" мин");
        return sb.toString().trim();
    }
}
