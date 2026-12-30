package com.apklimit.core;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Tracks which package is in the foreground from the UsageStats event stream.
 *
 * Moving between two screens of one app emits paused(A), resumed(B), stopped(A). The
 * late stop must not count as the app leaving the foreground, so resumed activities are
 * remembered per class instead of per package.
 *
 * Adapted from UsageForegroundState in expo-screen-time (MIT, see THIRD_PARTY_NOTICES).
 */
public final class ForegroundTracker {
    /** A same-app screen change briefly leaves nothing resumed; ignore gaps this short. */
    public static final long TRANSITION_GRACE_MS = 1500L;

    // UsageEvents.Event constants, kept local so this class has no Android dependency.
    public static final int ACTIVITY_RESUMED = 1;
    public static final int ACTIVITY_PAUSED = 2;
    public static final int SCREEN_NON_INTERACTIVE = 16;
    public static final int KEYGUARD_SHOWN = 17;
    public static final int ACTIVITY_STOPPED = 23;
    public static final int DEVICE_SHUTDOWN = 26;

    /** Package to resumed activity classes; the most recently resumed package is last. */
    private final LinkedHashMap<String, Set<String>> resumed = new LinkedHashMap<>();
    private String lastPackage;
    private long emptySinceMs;

    public void onEvent(long timestampMs, String packageName, String className, int type) {
        if (type == SCREEN_NON_INTERACTIVE || type == KEYGUARD_SHOWN || type == DEVICE_SHUTDOWN) {
            clear();
            return;
        }
        if (packageName == null || packageName.isEmpty()) return;
        String key = className == null ? "" : className;
        if (type == ACTIVITY_RESUMED) {
            Set<String> classes = resumed.remove(packageName);
            if (classes == null) classes = new HashSet<>();
            classes.add(key);
            resumed.put(packageName, classes);
            lastPackage = packageName;
        } else if (type == ACTIVITY_PAUSED || type == ACTIVITY_STOPPED) {
            Set<String> classes = resumed.get(packageName);
            if (classes == null || !classes.remove(key)) return;
            if (classes.isEmpty()) resumed.remove(packageName);
            if (resumed.isEmpty()) {
                lastPackage = packageName;
                emptySinceMs = timestampMs;
            }
        }
    }

    /** The foreground package at nowMs, or null when nothing is known to be open. */
    public String current(long nowMs) {
        String newest = null;
        for (Map.Entry<String, Set<String>> entry : resumed.entrySet()) newest = entry.getKey();
        if (newest != null) return newest;
        long gap = nowMs - emptySinceMs;
        return lastPackage != null && gap >= 0L && gap < TRANSITION_GRACE_MS ? lastPackage : null;
    }

    public void clear() {
        resumed.clear();
        lastPackage = null;
        emptySinceMs = 0L;
    }
}
