package com.apklimit.service;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Filters repeated UsageEvents returned by the monitor's intentionally overlapping
 * query windows. It preserves distinct events that share a timestamp.
 */
public final class ForegroundEventDeduplicator {
    private final int capacity;
    private final Set<String> recent = new LinkedHashSet<>();
    private long newestTimestamp = Long.MIN_VALUE;

    public ForegroundEventDeduplicator(int capacity) {
        if (capacity < 1) throw new IllegalArgumentException("capacity must be positive");
        this.capacity = capacity;
    }

    public synchronized boolean shouldProcess(long timestamp, String packageName, int eventType) {
        if (packageName == null || packageName.isEmpty() || timestamp < 0L) return false;
        if (timestamp < newestTimestamp) return false;
        String key = timestamp + "|" + eventType + "|" + packageName;
        if (!recent.add(key)) return false;
        if (timestamp > newestTimestamp) newestTimestamp = timestamp;
        while (recent.size() > capacity) {
            String first = recent.iterator().next();
            recent.remove(first);
        }
        return true;
    }

    public synchronized void reset() {
        recent.clear();
        newestTimestamp = Long.MIN_VALUE;
    }
}
