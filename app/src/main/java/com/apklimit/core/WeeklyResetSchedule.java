package com.apklimit.core;

import java.util.Calendar;

/** Local-time weekly reset calculation, isolated for deterministic unit testing. */
public final class WeeklyResetSchedule {
    private WeeklyResetSchedule() { }

    public static boolean isValid(int dayOfWeek, int hour, int minute) {
        return dayOfWeek >= Calendar.SUNDAY && dayOfWeek <= Calendar.SATURDAY
            && hour >= 0 && hour <= 23 && minute >= 0 && minute <= 59;
    }

    /** Returns the next local-calendar occurrence strictly after nowMs. */
    public static long next(int dayOfWeek, int hour, int minute, long nowMs) {
        if (!isValid(dayOfWeek, hour, minute)) {
            throw new IllegalArgumentException("Invalid weekly reset schedule");
        }
        Calendar calendar = Calendar.getInstance();
        calendar.setTimeInMillis(nowMs);
        calendar.set(Calendar.HOUR_OF_DAY, hour);
        calendar.set(Calendar.MINUTE, minute);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        int delta = (dayOfWeek - calendar.get(Calendar.DAY_OF_WEEK) + 7) % 7;
        if (delta == 0 && calendar.getTimeInMillis() <= nowMs) delta = 7;
        calendar.add(Calendar.DAY_OF_YEAR, delta);
        return calendar.getTimeInMillis();
    }
}
