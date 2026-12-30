package com.apklimit.core;

/** Decides whether a selected app is locked right now, and how long it has left if not. */
public final class LockPolicy {
    public enum Reason { NONE, DAILY, SCHEDULE, WEEKLY }

    /** Everything the decision depends on, so it can be tested without Android. */
    public static final class Input {
        public long nowMs;
        public long weeklyUsedMs;
        public long weeklyLimitMs;
        public long weeklyResetMs;
        public long streakMs;
        public long dailyUsedMs;
        /** 0 means this app has no daily limit. */
        public long dailyLimitMs;
        public long nextMidnightMs;
        /** End of the running block window, or 0. */
        public long scheduleUntilMs;
        /** Start of the next block window, or 0. */
        public long scheduleNextStartMs;
        /** End of a running emergency pass for this app, or 0. */
        public long emergencyUntilMs;
    }

    public static final class Decision {
        public final Reason reason;
        /** When the lock ends; 0 when not locked. */
        public final long untilMs;
        /** Real time until the nearest lock; Long.MAX_VALUE when nothing is close. */
        public final long remainingMs;
        /** Which limit remainingMs refers to. */
        public final Reason nextReason;
        public final boolean emergency;

        Decision(Reason reason, long untilMs, long remainingMs, Reason nextReason, boolean emergency) {
            this.reason = reason;
            this.untilMs = untilMs;
            this.remainingMs = remainingMs;
            this.nextReason = nextReason;
            this.emergency = emergency;
        }

        public boolean locked() { return reason != Reason.NONE; }
    }

    private LockPolicy() { }

    public static Decision evaluate(Input in) {
        Reason reason = Reason.NONE;
        long until = 0L;
        // When several limits apply, report the one that ends last: that is when the app opens.
        if (in.dailyLimitMs > 0L && in.dailyUsedMs >= in.dailyLimitMs) {
            reason = Reason.DAILY;
            until = in.nextMidnightMs;
        }
        if (in.scheduleUntilMs > in.nowMs && in.scheduleUntilMs > until) {
            reason = Reason.SCHEDULE;
            until = in.scheduleUntilMs;
        }
        if (in.weeklyUsedMs >= in.weeklyLimitMs && in.weeklyResetMs > until) {
            reason = Reason.WEEKLY;
            until = in.weeklyResetMs;
        }
        boolean emergency = in.emergencyUntilMs > in.nowMs;
        if (reason != Reason.NONE && !emergency) {
            return new Decision(reason, until, 0L, reason, false);
        }
        if (reason != Reason.NONE) {
            return new Decision(Reason.NONE, 0L, in.emergencyUntilMs - in.nowMs, reason, true);
        }

        long remaining = ProgressiveCalculator.actualUntilWeighted(in.streakMs,
            WeeklyBudget.remaining(in.weeklyUsedMs, in.weeklyLimitMs));
        Reason next = Reason.WEEKLY;
        if (in.dailyLimitMs > 0L && in.dailyLimitMs - in.dailyUsedMs < remaining) {
            remaining = in.dailyLimitMs - in.dailyUsedMs;
            next = Reason.DAILY;
        }
        if (in.scheduleNextStartMs > in.nowMs && in.scheduleNextStartMs - in.nowMs < remaining) {
            remaining = in.scheduleNextStartMs - in.nowMs;
            next = Reason.SCHEDULE;
        }
        return new Decision(Reason.NONE, 0L, remaining, next, false);
    }
}
