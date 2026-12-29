package com.apklimit.core;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class ProgressiveCalculatorTest {
    private static final long MIN = 60_000L;

    @Test
    public void twentyMinuteSessionProducesThirtyFiveWeightedMinutes() {
        assertEquals(35L * MIN,
            ProgressiveCalculator.weightedDurationMs(0L, 20L * MIN));
    }

    @Test
    public void multiplierIncreasesEveryFiveMinutes() {
        assertEquals(1.0d, ProgressiveCalculator.multiplierAt(0L), 0.0001d);
        assertEquals(1.5d, ProgressiveCalculator.multiplierAt(5L * MIN), 0.0001d);
        assertEquals(2.0d, ProgressiveCalculator.multiplierAt(10L * MIN), 0.0001d);
        assertEquals(2.5d, ProgressiveCalculator.multiplierAt(15L * MIN), 0.0001d);
    }

    @Test
    public void partialSegmentKeepsCorrectMultiplier() {
        assertEquals(7L * MIN + 30_000L,
            ProgressiveCalculator.weightedDurationMs(5L * MIN, 5L * MIN));
    }
}
