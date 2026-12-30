package com.apklimit.core;

import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;

public class LockPolicyTest {
    private static final long MIN = 60_000L;
    private LockPolicy.Input in;

    @Before public void freshInput() {
        in = new LockPolicy.Input();
        in.nowMs = 1_000_000L;
        in.weeklyLimitMs = 600L * MIN;
        in.weeklyResetMs = in.nowMs + 5000L * MIN;
        in.nextMidnightMs = in.nowMs + 300L * MIN;
    }

    @Test public void openAppReportsNearestLimit() {
        in.dailyLimitMs = 30L * MIN;
        in.dailyUsedMs = 20L * MIN;
        LockPolicy.Decision d = LockPolicy.evaluate(in);
        assertFalse(d.locked());
        assertEquals(LockPolicy.Reason.DAILY, d.nextReason);
        assertEquals(10L * MIN, d.remainingMs);

        in.scheduleNextStartMs = in.nowMs + 3L * MIN;
        d = LockPolicy.evaluate(in);
        assertEquals(LockPolicy.Reason.SCHEDULE, d.nextReason);
        assertEquals(3L * MIN, d.remainingMs);
    }

    @Test public void eachLimitLocksOnItsOwn() {
        in.dailyLimitMs = 30L * MIN;
        in.dailyUsedMs = 30L * MIN;
        assertEquals(LockPolicy.Reason.DAILY, LockPolicy.evaluate(in).reason);
        assertEquals(in.nextMidnightMs, LockPolicy.evaluate(in).untilMs);
        in.dailyLimitMs = 0L;
        assertFalse(LockPolicy.evaluate(in).locked());
        in.scheduleUntilMs = in.nowMs + MIN;
        assertEquals(LockPolicy.Reason.SCHEDULE, LockPolicy.evaluate(in).reason);
        in.scheduleUntilMs = 0L;
        in.weeklyUsedMs = in.weeklyLimitMs;
        assertEquals(LockPolicy.Reason.WEEKLY, LockPolicy.evaluate(in).reason);
    }

    @Test public void overlappingLocksReportTheOneThatEndsLast() {
        in.weeklyUsedMs = in.weeklyLimitMs;
        in.dailyLimitMs = MIN;
        in.dailyUsedMs = MIN;
        in.scheduleUntilMs = in.nowMs + 9000L * MIN;
        assertEquals(LockPolicy.Reason.SCHEDULE, LockPolicy.evaluate(in).reason);
    }

    @Test public void emergencyPassOpensAndThenLocksAgain() {
        in.weeklyUsedMs = in.weeklyLimitMs;
        in.emergencyUntilMs = in.nowMs + 5L * MIN;
        LockPolicy.Decision d = LockPolicy.evaluate(in);
        assertFalse(d.locked());
        assertTrue(d.emergency);
        assertEquals(5L * MIN, d.remainingMs);
        in.nowMs = in.emergencyUntilMs;
        assertTrue(LockPolicy.evaluate(in).locked());
    }

    @Test public void weeklyTimeLeftAccountsForTheRisingMultiplier() {
        // 5 min at 1.0x + 5 min at 1.5x = 12.5 weighted minutes.
        assertEquals(10L * MIN, ProgressiveCalculator.actualUntilWeighted(0L, 750_000L));
        for (long streak : new long[]{0L, 123_456L, 17L * MIN}) {
            long budget = 95L * MIN;
            long actual = ProgressiveCalculator.actualUntilWeighted(streak, budget);
            assertEquals(budget, ProgressiveCalculator.weightedDurationMs(streak, actual), 10d);
        }
        assertEquals(0L, ProgressiveCalculator.actualUntilWeighted(0L, 0L));
    }

    @Test public void emergencyCountRenewsDailyAndIgnoresClockTampering() {
        assertEquals(2, EmergencyPass.remaining(20261229, 2, 20261230));
        assertEquals(1, EmergencyPass.remaining(20261230, 1, 20261230));
        assertEquals(0, EmergencyPass.remaining(20261230, 9, 20261230));
        assertEquals(0L, EmergencyPass.validUntil(1000L + EmergencyPass.DURATION_MS + 1L, 1000L));
        assertEquals(0L, EmergencyPass.validUntil(1000L, 1000L));
    }

    @Test public void dailyUseRestartsOnANewDay() {
        AppUsageState s = new AppUsageState();
        s.addDailyUse(20261230, 5L * MIN);
        s.addDailyUse(20261230, MIN);
        assertEquals(6L * MIN, s.dailyUsedOn(20261230));
        assertEquals(0L, s.dailyUsedOn(20261231));
        s.addDailyUse(20261231, MIN);
        assertEquals(MIN, s.dailyUsedOn(20261231));
    }

    @Test public void pinIsHashedWithSaltAndValidated() {
        byte[] salt = PinHasher.newSalt();
        byte[] hash = PinHasher.hash("2468", salt);
        assertTrue(PinHasher.matches("2468", salt, hash));
        assertFalse(PinHasher.matches("2469", salt, hash));
        assertFalse(PinHasher.isValidPin("123"));
        assertFalse(PinHasher.isValidPin("12a4"));
        assertFalse(PinHasher.isValidPin("123456789"));
    }
}
