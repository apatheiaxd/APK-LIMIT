package com.apklimit.core;

import java.util.Calendar;

/** Local calendar day helpers for limits that renew at midnight. */
public final class LocalDay {
    private LocalDay() { }

    /** A comparable yyyymmdd key for the local day that contains nowMs. */
    public static int key(long nowMs) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(nowMs);
        return c.get(Calendar.YEAR) * 10000 + (c.get(Calendar.MONTH) + 1) * 100
            + c.get(Calendar.DAY_OF_MONTH);
    }

    public static long nextMidnight(long nowMs) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(nowMs);
        c.add(Calendar.DAY_OF_YEAR, 1);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }
}
