package com.apklimit.core;

/** Limits the "five more minutes" button so it cannot replace the lock. */
public final class EmergencyPass {
    public static final long DURATION_MS = 5L * 60L * 1000L;
    public static final int MAX_PER_DAY = 2;

    private EmergencyPass() { }

    public static int remaining(int storedDay, int usedCount, int today) {
        int used = storedDay == today ? Math.max(0, usedCount) : 0;
        return Math.max(0, MAX_PER_DAY - used);
    }

    /** Ignores an end time that a clock change moved further away than one pass can last. */
    public static long validUntil(long untilMs, long nowMs) {
        return untilMs > nowMs && untilMs - nowMs <= DURATION_MS ? untilMs : 0L;
    }
}
