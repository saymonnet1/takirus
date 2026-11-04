package com.takirus.app.schedule;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Parsing of the "add at" arguments.
 *
 * Kept separate from the command handler and free of Android APIs so the rules
 * can be covered by plain unit tests: the interval syntax ("5", "1:30",
 * "2:03:10") and the optional date/time are easy to get subtly wrong.
 */
public final class AtParser {

    private AtParser() { }

    /** "5" is minutes, "1:30" hours and minutes, "2:03:10" days, hours, minutes. */
    public static long parseInterval(String value) {
        String[] parts = value.split(":");
        long minutes;

        try {
            if (parts.length == 1) {
                minutes = Long.parseLong(parts[0]);
            } else if (parts.length == 2) {
                long hours = Long.parseLong(parts[0]);
                long mins = Long.parseLong(parts[1]);
                if (mins >= 60) throw new IllegalArgumentException("минут должно быть меньше 60");
                minutes = hours * 60 + mins;
            } else if (parts.length == 3) {
                long days = Long.parseLong(parts[0]);
                long hours = Long.parseLong(parts[1]);
                long mins = Long.parseLong(parts[2]);
                if (hours >= 24) throw new IllegalArgumentException("часов должно быть меньше 24");
                if (mins >= 60) throw new IllegalArgumentException("минут должно быть меньше 60");
                minutes = days * 24 * 60 + hours * 60 + mins;
            } else {
                throw new IllegalArgumentException("интервал не понят: " + value);
            }
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("интервал не понят: " + value);
        }

        if (minutes < 1) throw new IllegalArgumentException("минимальный интервал — 1 минута");
        return minutes * 60000L;
    }

    /**
     * First run moment. Without a date the current day is used, without a time the
     * current time (so a bare "-p 5" begins right away).
     */
    public static long parseStart(String date, String time, long nowMillis) {
        TimeZone zone = TimeZone.getDefault();
        Calendar now = Calendar.getInstance(zone);
        now.setTimeInMillis(nowMillis);

        Calendar calendar = Calendar.getInstance(zone);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        calendar.set(Calendar.YEAR, now.get(Calendar.YEAR));
        calendar.set(Calendar.MONTH, now.get(Calendar.MONTH));
        calendar.set(Calendar.DAY_OF_MONTH, now.get(Calendar.DAY_OF_MONTH));
        calendar.set(Calendar.HOUR_OF_DAY, now.get(Calendar.HOUR_OF_DAY));
        calendar.set(Calendar.MINUTE, now.get(Calendar.MINUTE));

        if (date != null) {
            SimpleDateFormat format = new SimpleDateFormat("yyyy.MM.dd", Locale.US);
            format.setLenient(false);
            format.setTimeZone(zone);
            try {
                Date parsed = format.parse(date);
                Calendar c = Calendar.getInstance(zone);
                c.setTime(parsed);
                calendar.set(Calendar.YEAR, c.get(Calendar.YEAR));
                calendar.set(Calendar.MONTH, c.get(Calendar.MONTH));
                calendar.set(Calendar.DAY_OF_MONTH, c.get(Calendar.DAY_OF_MONTH));
                calendar.set(Calendar.HOUR_OF_DAY, 0);
                calendar.set(Calendar.MINUTE, 0);
            } catch (Exception e) {
                throw new IllegalArgumentException("дата не понята: " + date + " (нужно yyyy.mm.dd)");
            }
        }

        if (time != null) {
            SimpleDateFormat format = new SimpleDateFormat("HH:mm", Locale.US);
            format.setLenient(false);
            format.setTimeZone(zone);
            try {
                Date parsed = format.parse(time);
                Calendar c = Calendar.getInstance(zone);
                c.setTime(parsed);
                calendar.set(Calendar.HOUR_OF_DAY, c.get(Calendar.HOUR_OF_DAY));
                calendar.set(Calendar.MINUTE, c.get(Calendar.MINUTE));
            } catch (Exception e) {
                throw new IllegalArgumentException("время не понято: " + time + " (нужно hh:mm)");
            }
        }

        return calendar.getTimeInMillis();
    }

    /**
     * The next run that is still in the future. A start in the past keeps the
     * phase: "every 5 minutes from 12:00" run at 14:10, not at 14:07.
     */
    public static long nextRun(long startAt, long intervalMs, long nowMillis) {
        long next = startAt;
        if (next < nowMillis) {
            long steps = (nowMillis - next) / intervalMs + 1;
            next = next + steps * intervalMs;
        }
        return next;
    }
}
