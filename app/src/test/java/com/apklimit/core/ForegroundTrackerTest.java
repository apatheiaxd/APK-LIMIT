package com.apklimit.core;

import org.junit.Test;
import static org.junit.Assert.*;

public class ForegroundTrackerTest {
    private static final int RESUMED = ForegroundTracker.ACTIVITY_RESUMED;
    private static final int PAUSED = ForegroundTracker.ACTIVITY_PAUSED;
    private static final int STOPPED = ForegroundTracker.ACTIVITY_STOPPED;

    @Test public void lateStopOfPreviousScreenKeepsAppInForeground() {
        ForegroundTracker t = new ForegroundTracker();
        t.onEvent(100L, "app", "Feed", RESUMED);
        t.onEvent(200L, "app", "Feed", PAUSED);
        t.onEvent(210L, "app", "Video", RESUMED);
        t.onEvent(900L, "app", "Feed", STOPPED);
        assertEquals("app", t.current(60_000L));
    }

    @Test public void switchingAppsReportsTheNewApp() {
        ForegroundTracker t = new ForegroundTracker();
        t.onEvent(100L, "a", "A", RESUMED);
        t.onEvent(200L, "a", "A", PAUSED);
        t.onEvent(210L, "b", "B", RESUMED);
        t.onEvent(400L, "a", "A", STOPPED);
        assertEquals("b", t.current(10_000L));
    }

    @Test public void shortGapIsTreatedAsTransitionAndLongGapIsNot() {
        ForegroundTracker t = new ForegroundTracker();
        t.onEvent(100L, "a", "A", RESUMED);
        t.onEvent(1000L, "a", "A", PAUSED);
        assertEquals("a", t.current(1200L));
        assertNull(t.current(1000L + ForegroundTracker.TRANSITION_GRACE_MS));
    }

    @Test public void screenOffAndKeyguardCloseEverythingImmediately() {
        for (int type : new int[]{ForegroundTracker.SCREEN_NON_INTERACTIVE,
                ForegroundTracker.KEYGUARD_SHOWN, ForegroundTracker.DEVICE_SHUTDOWN}) {
            ForegroundTracker t = new ForegroundTracker();
            t.onEvent(100L, "a", "A", RESUMED);
            t.onEvent(200L, "android", null, type);
            assertNull(t.current(201L));
        }
    }

    @Test public void splitScreenFallsBackToTheAppStillOpen() {
        ForegroundTracker t = new ForegroundTracker();
        t.onEvent(100L, "a", "A", RESUMED);
        t.onEvent(200L, "b", "B", RESUMED);
        assertEquals("b", t.current(300L));
        t.onEvent(400L, "b", "B", PAUSED);
        assertEquals("a", t.current(9000L));
    }
}
