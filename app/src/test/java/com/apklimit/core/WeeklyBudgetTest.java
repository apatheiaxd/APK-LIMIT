package com.apklimit.core;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class WeeklyBudgetTest {
    @Test public void contributionIsCappedAtRemainingBudget() {
        assertEquals(500L, WeeklyBudget.acceptedContribution(900L, 1400L, 800L));
    }
    @Test public void contributionIsZeroWhenBudgetIsExhausted() {
        assertEquals(0L, WeeklyBudget.acceptedContribution(1000L, 1000L, 500L));
    }
    @Test public void negativeInputsAreClamped() {
        assertEquals(0L, WeeklyBudget.acceptedContribution(-5L, -1L, 300L));
        assertEquals(0L, WeeklyBudget.acceptedContribution(0L, 1000L, -20L));
    }
    @Test public void remainingNeverBecomesNegative() {
        assertEquals(0L, WeeklyBudget.remaining(1500L, 1000L));
        assertEquals(300L, WeeklyBudget.remaining(700L, 1000L));
    }
}
