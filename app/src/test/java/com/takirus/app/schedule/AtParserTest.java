package com.takirus.app.schedule;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.util.Calendar;
import java.util.TimeZone;

/** The "add at" syntax, checked without a device. */
public class AtParserTest {

    private static final long MINUTE = 60000L;
    private static final long HOUR = 60 * MINUTE;
    private static final long DAY = 24 * HOUR;

    @Test
    public void intervalOfOneNumberIsMinutes() {
        assertEquals(5 * MINUTE, AtParser.parseInterval("5"));
        assertEquals(1 * MINUTE, AtParser.parseInterval("1"));
        assertEquals(120 * MINUTE, AtParser.parseInterval("120"));
    }

    @Test
    public void twoPartsAreHoursAndMinutes() {
        assertEquals(90 * MINUTE, AtParser.parseInterval("1:30"));
        assertEquals(2 * HOUR + 5 * MINUTE, AtParser.parseInterval("2:05"));
    }

    @Test
    public void threePartsAreDaysHoursMinutes() {
        assertEquals(2 * DAY + 3 * HOUR + 10 * MINUTE, AtParser.parseInterval("2:03:10"));
        assertEquals(1 * DAY, AtParser.parseInterval("1:00:00"));
    }

    @Test
    public void badIntervalsAreRejected() {
        for (String value : new String[]{"0", "0:00", "0:00:00", "1:60", "1:24:00", "1:00:60", "abc", "1:2:3:4", ""}) {
            try {
                AtParser.parseInterval(value);
                fail("accepted: " + value);
            } catch (IllegalArgumentException expected) {
                // expected
            }
        }
    }

    @Test
    public void startWithoutDateAndTimeIsNow() {
        long now = System.currentTimeMillis();
        long start = AtParser.parseStart(null, null, now);
        assertTrue(Math.abs(start - now) < 2 * MINUTE);
    }

    @Test
    public void startUsesTheGivenDateAndTime() {
        Calendar base = Calendar.getInstance(TimeZone.getDefault());
        base.set(2026, Calendar.NOVEMBER, 4, 14, 0, 0);
        base.set(Calendar.MILLISECOND, 0);

        long start = AtParser.parseStart("2026.11.15", "09:30", base.getTimeInMillis());

        Calendar parsed = Calendar.getInstance(TimeZone.getDefault());
        parsed.setTimeInMillis(start);
        assertEquals(2026, parsed.get(Calendar.YEAR));
        assertEquals(Calendar.NOVEMBER, parsed.get(Calendar.MONTH));
        assertEquals(15, parsed.get(Calendar.DAY_OF_MONTH));
        assertEquals(9, parsed.get(Calendar.HOUR_OF_DAY));
        assertEquals(30, parsed.get(Calendar.MINUTE));
    }

    @Test
    public void timeOnlyKeepsTodaysDateEvenWhenItIsInThePast() {
        Calendar base = Calendar.getInstance(TimeZone.getDefault());
        base.set(2026, Calendar.NOVEMBER, 4, 14, 0, 0);
        base.set(Calendar.MILLISECOND, 0);

        long start = AtParser.parseStart(null, "12:00", base.getTimeInMillis());

        Calendar parsed = Calendar.getInstance(TimeZone.getDefault());
        parsed.setTimeInMillis(start);
        assertEquals(4, parsed.get(Calendar.DAY_OF_MONTH));
        assertEquals(12, parsed.get(Calendar.HOUR_OF_DAY));
    }

    @Test
    public void nextRunKeepsThePhaseOfAPastStart() {
        long start = 0;
        long now = 14 * HOUR + 7 * MINUTE;
        assertEquals(14 * HOUR + 10 * MINUTE,
                AtParser.nextRun(start, 5 * MINUTE, now));
    }

    @Test
    public void nextRunEqualsStartWhenItIsStillAhead() {
        long start = 20 * HOUR;
        long now = 14 * HOUR;
        assertEquals(start, AtParser.nextRun(start, 5 * MINUTE, now));
    }
}
