package com.apklimit.core;

import org.junit.Test;
import java.util.Calendar;
import java.util.TimeZone;
import static org.junit.Assert.*;

public class WeeklyResetScheduleTest {
    @Test public void rejectsInvalidScheduleFields() {
        assertFalse(WeeklyResetSchedule.isValid(0, 0, 0));
        assertFalse(WeeklyResetSchedule.isValid(8, 0, 0));
        assertFalse(WeeklyResetSchedule.isValid(Calendar.MONDAY, 24, 0));
        assertFalse(WeeklyResetSchedule.isValid(Calendar.MONDAY, 12, 60));
        assertTrue(WeeklyResetSchedule.isValid(Calendar.MONDAY, 23, 59));
    }

    @Test public void sameDayFutureTimeUsesToday() {
        Calendar now = new Calendar.Builder().setTimeZone(TimeZone.getTimeZone("UTC"))
            .setDate(2026, Calendar.DECEMBER, 28).setTimeOfDay(10, 0, 0).build();
        long next = WeeklyResetSchedule.next(Calendar.MONDAY, 12, 30, now.getTimeInMillis());
        Calendar result = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        result.setTimeInMillis(next);
        assertEquals(28, result.get(Calendar.DAY_OF_MONTH));
        assertEquals(12, result.get(Calendar.HOUR_OF_DAY));
        assertEquals(30, result.get(Calendar.MINUTE));
    }

    @Test public void sameDayPastTimeMovesToNextWeek() {
        Calendar now = new Calendar.Builder().setTimeZone(TimeZone.getTimeZone("UTC"))
            .setDate(2026, Calendar.DECEMBER, 28).setTimeOfDay(13, 0, 0).build();
        long next = WeeklyResetSchedule.next(Calendar.MONDAY, 12, 30, now.getTimeInMillis());
        Calendar result = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        result.setTimeInMillis(next);
        assertEquals(4, result.get(Calendar.DAY_OF_MONTH));
        assertEquals(Calendar.JANUARY, result.get(Calendar.MONTH));
        assertEquals(2027, result.get(Calendar.YEAR));
    }

    @Test public void exactBoundaryMovesOneWeekForward() {
        Calendar boundary = new Calendar.Builder().setTimeZone(TimeZone.getTimeZone("UTC"))
            .setDate(2026, Calendar.DECEMBER, 28).setTimeOfDay(0, 0, 0).build();
        long next = WeeklyResetSchedule.next(Calendar.MONDAY, 0, 0, boundary.getTimeInMillis());
        assertEquals(boundary.getTimeInMillis() + 7L * 24L * 60L * 60L * 1000L, next);
    }
}
