package com.apklimit.core;

/**
 * Progressive accounting: the multiplier rises by 0.5x at each five-minute
 * streak boundary. The returned value is weighted duration, not wall time.
 */
public final class ProgressiveCalculator {
    public static final long STEP_MS = 5L * 60L * 1000L;

    private ProgressiveCalculator() { }

    public static long weightedDurationMs(long currentStreakMs, long addedActualMs) {
        if (addedActualMs <= 0L) return 0L;
        long streak = Math.max(0L, currentStreakMs);
        long remaining = addedActualMs;
        double weighted = 0.0d;
        while (remaining > 0L) {
            long positionInStep = streak % STEP_MS;
            long untilBoundary = STEP_MS - positionInStep;
            long segment = Math.min(remaining, untilBoundary);
            long tier = streak / STEP_MS;
            double multiplier = 1.0d + (0.5d * tier);
            weighted += segment * multiplier;
            streak += segment;
            remaining -= segment;
        }
        return Math.round(weighted);
    }

    /** Real time that can still be used before the given weighted budget runs out. */
    public static long actualUntilWeighted(long currentStreakMs, long weightedBudgetMs) {
        long streak = Math.max(0L, currentStreakMs);
        double budget = Math.max(0L, weightedBudgetMs);
        double actual = 0d;
        while (budget > 0d) {
            long segment = STEP_MS - streak % STEP_MS;
            double multiplier = multiplierAt(streak);
            if (segment * multiplier >= budget) return Math.round(actual + budget / multiplier);
            budget -= segment * multiplier;
            actual += segment;
            streak += segment;
        }
        return Math.round(actual);
    }

    public static double multiplierAt(long streakMs) {
        long safe = Math.max(0L, streakMs);
        return 1.0d + (0.5d * (safe / STEP_MS));
    }
}
