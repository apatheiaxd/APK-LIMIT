package com.apklimit.core;

import org.junit.Test;
import static org.junit.Assert.*;

public class UsageAccountingTest {
    @Test public void actualCycleAndWeightedWeeklyContributionAreSeparate() {
        AppUsageState state = new AppUsageState();
        UsageAccounting.Result result = UsageAccounting.apply(state,
            20L * 60_000L, 0L, 10L * 60_000L, 5L * 60L * 60_000L);
        assertEquals(20L * 60_000L, result.countedActualMs);
        assertEquals(10L * 60_000L, result.acceptedWeightedMs);
        assertEquals(10L * 60_000L, result.weeklyUsedMs);
        assertEquals(20L * 60_000L, state.cycleActualMs);
        assertEquals(20L * 60_000L, state.streakMs);
        assertTrue(result.weeklyExhausted);
        assertFalse(state.waitingForReopen);
    }

    @Test public void cycleStopsAtFiveHoursAndWaitsForReopen() {
        AppUsageState state = new AppUsageState();
        state.cycleActualMs = 5L * 60L * 60_000L - 60_000L;
        state.streakMs = 60_000L;
        UsageAccounting.Result result = UsageAccounting.apply(state,
            5L * 60_000L, 0L, Long.MAX_VALUE, 5L * 60L * 60_000L);
        assertEquals(60_000L, result.countedActualMs);
        assertTrue(result.cycleCompleted);
        assertTrue(result.waitingForReopen);
        assertEquals(0L, state.cycleActualMs);
        assertEquals(0L, state.streakMs);
    }

    @Test public void waitingCycleDoesNotAccumulateTime() {
        AppUsageState state = new AppUsageState();
        state.waitingForReopen = true;
        UsageAccounting.Result result = UsageAccounting.apply(state,
            30_000L, 100L, 1000L);
        assertEquals(0L, result.countedActualMs);
        assertEquals(100L, result.weeklyUsedMs);
        assertEquals(0L, state.cycleActualMs);
    }

    @Test public void weeklyBudgetCapsContributionWithoutOvercounting() {
        AppUsageState state = new AppUsageState();
        UsageAccounting.Result result = UsageAccounting.apply(state,
            10L * 60_000L, 9_900L, 10_000L, 5L * 60L * 60_000L);
        assertEquals(100L, result.acceptedWeightedMs);
        assertEquals(10_000L, result.weeklyUsedMs);
        assertTrue(result.weeklyExhausted);
        assertEquals(10L * 60_000L, state.cycleActualMs);
    }

    @Test public void zeroOrNegativeElapsedDoesNotMutateState() {
        AppUsageState state = new AppUsageState();
        state.cycleActualMs = 123L;
        UsageAccounting.Result result = UsageAccounting.apply(state, -5L, 20L, 100L);
        assertEquals(0L, result.countedActualMs);
        assertEquals(123L, state.cycleActualMs);
    }

    @Test public void preCompletedCycleTransitionsToWaitingWithoutAddingUsage() {
        AppUsageState state = new AppUsageState();
        state.cycleActualMs = 5L * 60L * 60_000L;
        state.streakMs = 5L * 60L * 60_000L;
        UsageAccounting.Result result = UsageAccounting.apply(state, 1000L,
            0L, 10L * 60L * 60_000L);
        assertEquals(0L, result.countedActualMs);
        assertTrue(result.cycleCompleted);
        assertTrue(state.waitingForReopen);
        assertEquals(0L, state.cycleActualMs);
    }

    @Test public void exhaustedWeeklyBudgetStillCapsAcceptedContributionAtZero() {
        AppUsageState state = new AppUsageState();
        UsageAccounting.Result result = UsageAccounting.apply(state, 60_000L,
            5000L, 5000L, 5L * 60L * 60_000L);
        assertEquals(0L, result.acceptedWeightedMs);
        assertEquals(5000L, result.weeklyUsedMs);
        assertTrue(result.weeklyExhausted);
        assertEquals(60_000L, state.cycleActualMs);
    }

    @Test public void cycleDoesNotAdvancePastFiveHourBoundary() {
        AppUsageState state = new AppUsageState();
        state.cycleActualMs = 5L * 60L * 60_000L - 2000L;
        UsageAccounting.Result result = UsageAccounting.apply(state, 30_000L,
            0L, Long.MAX_VALUE);
        assertEquals(2000L, result.countedActualMs);
        assertTrue(result.cycleCompleted);
        assertTrue(result.waitingForReopen);
    }

    @Test public void negativePersistedDurationsDoNotCreateNegativeAccounting() {
        AppUsageState state = new AppUsageState();
        state.cycleActualMs = -50L;
        state.streakMs = -100L;
        UsageAccounting.Result result = UsageAccounting.apply(state, 1000L, -20L, -10L);
        assertTrue(result.countedActualMs >= 0L);
        assertTrue(result.acceptedWeightedMs >= 0L);
        assertTrue(result.weeklyUsedMs >= 0L);
    }
}
