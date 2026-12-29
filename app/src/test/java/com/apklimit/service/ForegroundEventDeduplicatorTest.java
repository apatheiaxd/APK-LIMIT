package com.apklimit.service;

import org.junit.Test;
import static org.junit.Assert.*;

public class ForegroundEventDeduplicatorTest {
    @Test public void rejectsExactOverlapDuplicate() {
        ForegroundEventDeduplicator d = new ForegroundEventDeduplicator(8);
        assertTrue(d.shouldProcess(100L, "app.a", 1));
        assertFalse(d.shouldProcess(100L, "app.a", 1));
    }

    @Test public void preservesDifferentEventsAtSameTimestamp() {
        ForegroundEventDeduplicator d = new ForegroundEventDeduplicator(8);
        assertTrue(d.shouldProcess(100L, "app.a", 1));
        assertTrue(d.shouldProcess(100L, "app.b", 1));
        assertTrue(d.shouldProcess(100L, "app.a", 2));
    }

    @Test public void rejectsOutOfOrderOlderEvents() {
        ForegroundEventDeduplicator d = new ForegroundEventDeduplicator(8);
        assertTrue(d.shouldProcess(200L, "app.a", 1));
        assertFalse(d.shouldProcess(199L, "app.b", 1));
    }

    @Test public void acceptsNewEventsAfterReset() {
        ForegroundEventDeduplicator d = new ForegroundEventDeduplicator(8);
        assertTrue(d.shouldProcess(200L, "app.a", 1));
        d.reset();
        assertTrue(d.shouldProcess(100L, "app.a", 1));
    }

    @Test public void boundsRecentEventMemory() {
        ForegroundEventDeduplicator d = new ForegroundEventDeduplicator(2);
        assertTrue(d.shouldProcess(1L, "a", 1));
        assertTrue(d.shouldProcess(2L, "b", 1));
        assertTrue(d.shouldProcess(3L, "c", 1));
        assertFalse(d.shouldProcess(1L, "a", 1)); // older than newest timestamp
    }
}
