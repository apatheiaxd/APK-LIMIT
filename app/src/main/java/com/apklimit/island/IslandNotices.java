package com.apklimit.island;

/** Chooses when the island should speak up, so each warning is shown once per crossing. */
public final class IslandNotices {
    public enum Notice { NONE, OPENED, MULTIPLIER_UP, FIVE_MINUTES, ONE_MINUTE }

    private static final long MINUTE = 60_000L;
    private long previousRemainingMs = -1L;
    private double previousMultiplier;

    /** Call when a selected app comes to the foreground. */
    public void reset() {
        previousRemainingMs = -1L;
        previousMultiplier = 0d;
    }

    public Notice onTick(long remainingMs, double multiplier) {
        Notice notice = Notice.NONE;
        if (previousRemainingMs < 0L) {
            notice = remainingMs <= MINUTE ? Notice.ONE_MINUTE
                : remainingMs <= 5L * MINUTE ? Notice.FIVE_MINUTES : Notice.OPENED;
        } else if (crossed(remainingMs, MINUTE)) {
            notice = Notice.ONE_MINUTE;
        } else if (crossed(remainingMs, 5L * MINUTE)) {
            notice = Notice.FIVE_MINUTES;
        } else if (multiplier > previousMultiplier) {
            notice = Notice.MULTIPLIER_UP;
        }
        previousRemainingMs = Math.max(0L, remainingMs);
        previousMultiplier = multiplier;
        return notice;
    }

    private boolean crossed(long remainingMs, long threshold) {
        return previousRemainingMs > threshold && remainingMs <= threshold;
    }
}
