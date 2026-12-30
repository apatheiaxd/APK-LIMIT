package com.apklimit.core;

import java.util.Calendar;

/**
 * A daily block window such as 22:00 to 05:00. A window that crosses midnight belongs to
 * the day it starts on. Day bits: bit 0 is Sunday, bit 6 is Saturday.
 */
public final class BlockSchedule {
    public static final int ALL_DAYS = 0x7F;

    public final boolean enabled;
    public final int startMinute;
    public final int endMinute;
    public final int days;

    public BlockSchedule(boolean enabled, int startMinute, int endMinute, int days) {
        this.enabled = enabled;
        this.startMinute = clampMinute(startMinute);
        this.endMinute = clampMinute(endMinute);
        this.days = days & ALL_DAYS;
    }

    private static int clampMinute(int value) {
        return Math.max(0, Math.min(1439, value));
    }

    private boolean usable() {
        return enabled && days != 0 && startMinute != endMinute;
    }

    /** End of the window that contains nowMs, or 0 when the schedule is not blocking now. */
    public long activeUntil(long nowMs) {
        if (!usable()) return 0L;
        // A window that started yesterday can still be running after midnight.
        for (int offset = -1; offset <= 0; offset++) {
            long start = startOn(nowMs, offset);
            if (start == 0L) continue;
            long end = endOf(start);
            if (nowMs >= start && nowMs < end) return end;
        }
        return 0L;
    }

    /** Start of the next window strictly after nowMs, or 0 when there is none. */
    public long nextStart(long nowMs) {
        if (!usable()) return 0L;
        for (int offset = 0; offset <= 7; offset++) {
            long start = startOn(nowMs, offset);
            if (start > nowMs) return start;
        }
        return 0L;
    }

    private long startOn(long nowMs, int dayOffset) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(nowMs);
        c.add(Calendar.DAY_OF_YEAR, dayOffset);
        if ((days & (1 << (c.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY))) == 0) return 0L;
        setMinute(c, startMinute);
        return c.getTimeInMillis();
    }

    private long endOf(long startMs) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(startMs);
        if (endMinute <= startMinute) c.add(Calendar.DAY_OF_YEAR, 1);
        setMinute(c, endMinute);
        return c.getTimeInMillis();
    }

    private static void setMinute(Calendar c, int minuteOfDay) {
        c.set(Calendar.HOUR_OF_DAY, minuteOfDay / 60);
        c.set(Calendar.MINUTE, minuteOfDay % 60);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
    }
}
