package com.takirus.app.schedule;

import android.content.Context;

import com.takirus.framework.common.Log;
import com.takirus.framework.interfaces.ILogger;
import com.takirus.ttelegram.transporttelegram.LoginActivity;
import com.takirus.ttelegram.transporttelegram.transport.TelegramTransport;

import java.util.ArrayList;
import java.util.List;
import java.util.Timer;
import java.util.TimerTask;

/**
 * Runs the scheduled commands.
 *
 * One daemon timer wakes up every 15 seconds, compares the next run time of each
 * task with the clock, and passes the due commands to the transport, which
 * dispatches them through the CommandBus exactly like a message from the chat.
 * The next run is stored, so a restart does not replay a burst of missed runs:
 * missed slots are skipped and the schedule continues at the right phase.
 */
public class Scheduler {

    private static final long TICK_MS = 15000L;

    private static final ILogger logger = Log.Instance();

    private final ScheduleStore store;
    private final List<ScheduledTask> tasks = new ArrayList<>();
    private Timer timer;

    public Scheduler(Context context) {
        store = new ScheduleStore(context);
        tasks.addAll(store.load());
        alignToClock();
    }

    /** Starts the timer; safe to call twice. */
    public synchronized void start() {
        if (timer != null) return;
        timer = new Timer("takirus-schedule", true);
        timer.schedule(new TimerTask() {
            @Override public void run() {
                try {
                    tick();
                } catch (Exception e) {
                    logger.error(e);
                }
            }
        }, 5000L, TICK_MS);
    }

    public synchronized void stop() {
        if (timer != null) {
            timer.cancel();
            timer = null;
        }
    }

    public synchronized List<ScheduledTask> getTasks() {
        return new ArrayList<>(tasks);
    }

    public synchronized void add(ScheduledTask task) {
        tasks.add(task);
        persist();
    }

    /** Removes by full id, by unique id prefix, or by the 1-based position. */
    public synchronized ScheduledTask remove(String key) {
        if (key == null) return null;
        String wanted = key.trim().toLowerCase(java.util.Locale.US);

        ScheduledTask found = null;
        try {
            int index = Integer.parseInt(wanted);
            if (index >= 1 && index <= tasks.size()) found = tasks.get(index - 1);
        } catch (Exception ignored) {
            for (ScheduledTask task : tasks) {
                if (task.id.toLowerCase(java.util.Locale.US).startsWith(wanted)) {
                    found = task;
                    break;
                }
            }
        }

        if (found != null) {
            tasks.remove(found);
            persist();
        }
        return found;
    }

    /** Skips the slots that passed while the app was not running. */
    private synchronized void alignToClock() {
        long now = System.currentTimeMillis();
        boolean changed = false;
        for (ScheduledTask task : tasks) {
            if (task.intervalMs <= 0) continue;
            int guard = 0;
            while (task.nextAt <= now && guard++ < 10000) {
                task.nextAt += task.intervalMs;
                changed = true;
            }
        }
        if (changed) persist();
    }

    private synchronized void tick() {
        long now = System.currentTimeMillis();
        boolean changed = false;

        for (ScheduledTask task : tasks) {
            if (task.intervalMs <= 0 || task.nextAt > now) continue;

            int result = run(task.command);
            if (result == TelegramTransport.RESULT_NOT_READY) {
                // The transport is not authorised yet: keep the slot and try again
                // on the next tick instead of silently losing the run.
                continue;
            }

            task.nextAt += task.intervalMs;
            while (task.nextAt <= now) task.nextAt += task.intervalMs;
            changed = true;
        }

        if (changed) persist();
    }

    private int run(String command) {
        if (command == null || command.trim().isEmpty()) return TelegramTransport.RESULT_UNKNOWN;
        TelegramTransport transport = LoginActivity.GetTransport();
        if (transport == null) {
            logger.warn("schedule: transport is not ready, command postponed: " + command);
            return TelegramTransport.RESULT_NOT_READY;
        }
        return transport.runScheduled(command);
    }

    private void persist() {
        store.save(tasks);
    }
}
