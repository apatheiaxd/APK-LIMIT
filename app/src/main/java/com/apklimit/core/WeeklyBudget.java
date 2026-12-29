package com.apklimit.core;

/** Pure helpers for enforcing a hard ceiling on the shared weekly weighted budget. */
public final class WeeklyBudget {
    private WeeklyBudget() { }

    public static long acceptedContribution(long usedMs, long limitMs, long requestedMs) {
        long used = Math.max(0L, usedMs);
        long limit = Math.max(0L, limitMs);
        long requested = Math.max(0L, requestedMs);
        return Math.min(requested, Math.max(0L, limit - used));
    }

    public static long remaining(long usedMs, long limitMs) {
        return Math.max(0L, Math.max(0L, limitMs) - Math.max(0L, usedMs));
    }
}
