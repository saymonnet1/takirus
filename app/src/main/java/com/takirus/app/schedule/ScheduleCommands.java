package com.takirus.app.schedule;

import com.takirus.common.commands.CommandBus;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Remote commands for the schedule:
 *
 *   add at [-d yyyy.mm.dd] [-t hh:mm] -p &lt;interval&gt; &lt;command&gt;
 *   get at
 *   del at &lt;id | number&gt;
 *
 * The interval is one number (minutes), "h:mm" (hours and minutes) or
 * "d:hh:mm" (days, hours and minutes). The date and the time are optional: the
 * schedule then begins right away.
 */
public class ScheduleCommands implements CommandBus.Handler {

    private static final String USAGE =
            "формат: add at [-d 2026.11.15] [-t 12:00] -p 5 photo\n"
                    + "  -p 5 — каждые 5 минут, -p 1:30 — каждые 1 ч 30 мин, "
                    + "-p 2:03:10 — каждые 2 д 3 ч 10 мин\n"
                    + "  -d и -t не обязательны\n"
                    + "get at — список, del at <номер> — удалить";

    private final Scheduler scheduler;

    public ScheduleCommands(Scheduler scheduler) {
        this.scheduler = scheduler;
    }

    @Override
    public boolean onCommand(String raw, CommandBus.Responder responder) {
        if (raw == null) return false;

        String command = raw.trim();
        if (command.startsWith("/")) command = command.substring(1).trim();
        command = command.replaceAll("\\s+", " ").toLowerCase(Locale.US);
        if (command.isEmpty()) return false;

        if ("get at".equals(command) || "at".equals(command)) {
            reply(responder, list());
            return true;
        }

        if (command.startsWith("del at ")) {
            String key = command.substring("del at ".length()).trim();
            ScheduledTask removed = scheduler.remove(key);
            if (removed == null) {
                reply(responder, "не нашёл такую задачу. get at — список");
            } else {
                reply(responder, "удалено: " + removed.command
                        + " (каждые " + removed.intervalText() + ")");
            }
            return true;
        }

        if (command.startsWith("add at ")) {
            return add(command.substring("add at ".length()).trim(), responder);
        }

        return false;
    }

    //region add

    private boolean add(String rest, CommandBus.Responder responder) {
        String date = null;
        String time = null;
        String period = null;

        String[] tokens = rest.split(" ");
        int i = 0;
        StringBuilder command = new StringBuilder();

        while (i < tokens.length) {
            String token = tokens[i];
            if ("-d".equals(token) || "-t".equals(token) || "-p".equals(token)) {
                if (i + 1 >= tokens.length) {
                    reply(responder, "у " + token + " нет значения\n" + USAGE);
                    return true;
                }
                String value = tokens[i + 1];
                if ("-d".equals(token)) date = value;
                else if ("-t".equals(token)) time = value;
                else period = value;
                i += 2;
                continue;
            }
            // Everything from the first plain word belongs to the command itself.
            for (int k = i; k < tokens.length; k++) {
                if (command.length() > 0) command.append(' ');
                command.append(tokens[k]);
            }
            break;
        }

        if (period == null) {
            reply(responder, "нужен интервал -p\n" + USAGE);
            return true;
        }
        if (command.length() == 0) {
            reply(responder, "нужна команда после интервала\n" + USAGE);
            return true;
        }

        long intervalMs;
        try {
            intervalMs = AtParser.parseInterval(period);
        } catch (IllegalArgumentException e) {
            reply(responder, e.getMessage() + "\n" + USAGE);
            return true;
        }

        long start;
        try {
            start = AtParser.parseStart(date, time, System.currentTimeMillis());
        } catch (IllegalArgumentException e) {
            reply(responder, e.getMessage() + "\n" + USAGE);
            return true;
        }

        long now = System.currentTimeMillis();
        long next = AtParser.nextRun(start, intervalMs, now);

        ScheduledTask task = new ScheduledTask();
        task.command = command.toString();
        task.intervalMs = intervalMs;
        task.startAt = start;
        task.nextAt = next;
        scheduler.add(task);

        reply(responder, "добавлено: каждые " + task.intervalText()
                + ", первый запуск " + format(next) + "\nкоманда: " + task.command
                + "\nid " + task.id.substring(0, 6));
        return true;
    }



    //endregion

    private String list() {
        List<ScheduledTask> tasks = scheduler.getTasks();
        if (tasks.isEmpty()) return "расписание пустое.\n" + USAGE;

        StringBuilder sb = new StringBuilder("расписание (").append(tasks.size()).append("):");
        for (int i = 0; i < tasks.size(); i++) {
            ScheduledTask task = tasks.get(i);
            sb.append("\n").append(i + 1).append(") ")
                    .append(task.id.substring(0, 6))
                    .append(" · каждые ").append(task.intervalText())
                    .append(" · следующий ").append(format(task.nextAt))
                    .append("\n   ").append(task.command);
        }
        sb.append("\n\nудалить: del at <номер>");
        return sb.toString();
    }

    private String format(long millis) {
        return new SimpleDateFormat("yyyy.MM.dd HH:mm", Locale.US).format(new Date(millis));
    }

    private void reply(CommandBus.Responder responder, String text) {
        if (responder != null) responder.sendText(text);
    }
}
