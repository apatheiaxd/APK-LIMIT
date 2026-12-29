package com.apklimit.core;

/**
 * Pure accounting transition for one monitoring tick.
 * Actual cycle time is capped independently from weighted weekly contribution.
 */
public final class UsageAccounting {
    public static final long DEFAULT_CYCLE_LIMIT_MS = 5L * 60L * 60L * 1000L;

    private UsageAccounting() { }

    public static Result apply(AppUsageState state, long elapsedActualMs,
            long weeklyUsedMs, long weeklyLimitMs) {
        return apply(state, elapsedActualMs, weeklyUsedMs, weeklyLimitMs,
            DEFAULT_CYCLE_LIMIT_MS);
    }

    public static Result apply(AppUsageState state, long elapsedActualMs,
            long weeklyUsedMs, long weeklyLimitMs, long cycleLimitMs) {
        if (state == null) throw new IllegalArgumentException("state must not be null");
        long elapsed = Math.max(0L, elapsedActualMs);
        long cycleLimit = Math.max(0L, cycleLimitMs);
        long remainingCycle = Math.max(0L, cycleLimit - Math.max(0L, state.cycleActualMs));
        long safeWeeklyUsed = Math.max(0L, weeklyUsedMs);
        long safeWeeklyLimit = Math.max(0L, weeklyLimitMs);

        if (state.waitingForReopen || elapsed == 0L || cycleLimit == 0L) {
            return new Result(0L, 0L, safeWeeklyUsed, false,
                safeWeeklyUsed >= safeWeeklyLimit, state.waitingForReopen);
        }

        if (remainingCycle == 0L) {
            state.cycleActualMs = 0L;
            state.streakMs = 0L;
            state.waitingForReopen = true;
            state.leftAfterCycle = false;
            return new Result(0L, 0L, safeWeeklyUsed, true,
                safeWeeklyUsed >= safeWeeklyLimit, true);
        }

        long countedActual = Math.min(elapsed, remainingCycle);
        long requestedWeighted = ProgressiveCalculator.weightedDurationMs(
            state.streakMs, countedActual);
        long acceptedWeighted = WeeklyBudget.acceptedContribution(
            safeWeeklyUsed, safeWeeklyLimit, requestedWeighted);

        state.cycleActualMs += countedActual;
        state.streakMs += countedActual;
        boolean cycleCompleted = state.cycleActualMs >= cycleLimit;
        if (cycleCompleted) {
            state.cycleActualMs = 0L;
            state.streakMs = 0L;
            state.waitingForReopen = true;
            state.leftAfterCycle = false;
        }

        long nextWeeklyUsed = safeWeeklyUsed + acceptedWeighted;
        boolean weeklyExhausted = nextWeeklyUsed >= safeWeeklyLimit;
        return new Result(countedActual, acceptedWeighted, nextWeeklyUsed,
            cycleCompleted, weeklyExhausted, state.waitingForReopen);
    }

    public static final class Result {
        public final long countedActualMs;
        public final long acceptedWeightedMs;
        public final long weeklyUsedMs;
        public final boolean cycleCompleted;
        public final boolean weeklyExhausted;
        public final boolean waitingForReopen;

        private Result(long actual, long weighted, long weekly, boolean completed,
                boolean exhausted, boolean waiting) {
            countedActualMs = actual;
            acceptedWeightedMs = weighted;
            weeklyUsedMs = weekly;
            cycleCompleted = completed;
            weeklyExhausted = exhausted;
            waitingForReopen = waiting;
        }
    }
}
