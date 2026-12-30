package com.apklimit.core;

import org.junit.Test;
import java.util.Calendar;
import static org.junit.Assert.*;

public class BlockScheduleTest {
    /** 28 December 2026 is a Monday. */
    private static long at(int day, int hour, int minute) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(2026, Calendar.DECEMBER, day, hour, minute, 0);
        return c.getTimeInMillis();
    }

    private static int bit(int calendarDay) { return 1 << (calendarDay - Calendar.SUNDAY); }

    @Test public void overnightWindowRunsPastMidnight() {
        BlockSchedule s = new BlockSchedule(true, 22 * 60, 5 * 60, BlockSchedule.ALL_DAYS);
        assertEquals(at(29, 5, 0), s.activeUntil(at(28, 23, 0)));
        assertEquals(at(29, 5, 0), s.activeUntil(at(29, 4, 59)));
        assertEquals(0L, s.activeUntil(at(29, 5, 0)));
        assertEquals(0L, s.activeUntil(at(28, 21, 59)));
        assertEquals(at(28, 22, 0), s.nextStart(at(28, 21, 59)));
    }

    @Test public void overnightWindowBelongsToItsStartDay() {
        BlockSchedule s = new BlockSchedule(true, 22 * 60, 5 * 60, bit(Calendar.MONDAY));
        assertEquals(at(29, 5, 0), s.activeUntil(at(29, 2, 0)));
        assertEquals(0L, s.activeUntil(at(29, 23, 0)));
        assertEquals(0L, s.activeUntil(at(28, 2, 0)));
        assertEquals(at(28, 22, 0) + 7L * 86_400_000L, s.nextStart(at(29, 2, 0)));
    }

    @Test public void sameDayWindow() {
        BlockSchedule s = new BlockSchedule(true, 8 * 60, 12 * 60, BlockSchedule.ALL_DAYS);
        assertEquals(at(28, 12, 0), s.activeUntil(at(28, 8, 0)));
        assertEquals(at(29, 8, 0), s.nextStart(at(28, 8, 0)));
    }

    @Test public void disabledEmptyOrZeroLengthSchedulesNeverBlock() {
        long now = at(28, 23, 0);
        for (BlockSchedule s : new BlockSchedule[]{
                new BlockSchedule(false, 22 * 60, 5 * 60, BlockSchedule.ALL_DAYS),
                new BlockSchedule(true, 22 * 60, 5 * 60, 0),
                new BlockSchedule(true, 23 * 60, 23 * 60, BlockSchedule.ALL_DAYS)}) {
            assertEquals(0L, s.activeUntil(now));
            assertEquals(0L, s.nextStart(now));
        }
    }
}
