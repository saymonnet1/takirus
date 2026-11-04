package com.takirus.app.schedule;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.List;

/** Persistent list of scheduled commands. */
public class ScheduleStore {

    private static final String PREFS = "at.schedule";
    private static final String KEY = "TASKS";

    private final SharedPreferences prefs;

    public ScheduleStore(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public synchronized List<ScheduledTask> load() {
        List<ScheduledTask> result = new ArrayList<>();
        String raw = prefs.getString(KEY, "");
        if (raw == null || raw.isEmpty()) return result;
        try {
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                result.add(ScheduledTask.fromJson(array.getJSONObject(i)));
            }
        } catch (Exception ignored) {
        }
        return result;
    }

    public synchronized void save(List<ScheduledTask> tasks) {
        JSONArray array = new JSONArray();
        for (ScheduledTask task : tasks) {
            try {
                array.put(task.toJson());
            } catch (Exception ignored) {
            }
        }
        prefs.edit().putString(KEY, array.toString()).apply();
    }
}
