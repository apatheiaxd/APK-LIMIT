package com.apklimit.core;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONArray;

import java.util.Calendar;
import java.util.Iterator;
import java.util.Set;
import java.util.HashSet;

/** Local-only state store. No application usage data is uploaded. */
public final class AppLimitStore {
    public static final long CYCLE_LIMIT_MS = 5L * 60L * 60L * 1000L;
    public static final long STREAK_RESET_GAP_MS = 15L * 60L * 1000L;

    private static final String PREFS = "apk_limit_state";
    private static final String KEY_STATES = "app_states";
    private static final String KEY_SELECTED = "selected_packages";
    private static final String KEY_WEEKLY_USED = "weekly_used_ms";
    private static final String KEY_WEEKLY_LIMIT = "weekly_limit_ms";
    private static final String KEY_PENDING_LIMIT = "pending_weekly_limit_ms";
    private static final String KEY_RESET_DAY = "reset_day";
    private static final String KEY_RESET_HOUR = "reset_hour";
    private static final String KEY_RESET_MINUTE = "reset_minute";
    private static final String KEY_NEXT_RESET = "next_reset_ms";
    private static final String KEY_LAST_RESET = "last_reset_ms";
    private static final String KEY_SESSION_HISTORY = "session_history";
    private static final String KEY_ACTIVE_SESSION = "active_session";
    private static final int MAX_SESSION_HISTORY = 100;
    private static final String KEY_MONITOR_ENABLED = "monitor_enabled";
    private static final String KEY_DAILY_LIMITS = "daily_limits_min";
    private static final String KEY_SCHEDULE_ENABLED = "schedule_enabled";
    private static final String KEY_SCHEDULE_START = "schedule_start_min";
    private static final String KEY_SCHEDULE_END = "schedule_end_min";
    private static final String KEY_SCHEDULE_DAYS = "schedule_days";
    private static final String KEY_EMERGENCY_DAY = "emergency_day";
    private static final String KEY_EMERGENCY_COUNT = "emergency_count";
    private static final String KEY_EMERGENCY_PACKAGE = "emergency_package";
    private static final String KEY_EMERGENCY_UNTIL = "emergency_until_ms";
    private static final String KEY_PIN_HASH = "pin_hash";
    private static final String KEY_PIN_SALT = "pin_salt";
    private static final String KEY_PIN_FAILURES = "pin_failures";
    private static final String KEY_PIN_BLOCKED_UNTIL = "pin_blocked_until_ms";
    private static final String KEY_ISLAND_ENABLED = "island_enabled";
    private static final String KEY_ISLAND_X = "island_offset_x_dp";
    private static final String KEY_ISLAND_Y = "island_offset_y_dp";
    private static final int PIN_ATTEMPTS = 5;
    private static final long PIN_BLOCK_MS = 30_000L;

    private AppLimitStore() { }

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static synchronized Set<String> getSelectedPackages(Context c) {
        Set<String> raw = prefs(c).getStringSet(KEY_SELECTED, new HashSet<>());
        return new HashSet<>(raw == null ? new HashSet<>() : raw);
    }

    public static synchronized void setSelectedPackages(Context c, Set<String> packages) {
        prefs(c).edit().putStringSet(KEY_SELECTED, new HashSet<>(packages)).apply();
    }

    public static synchronized AppUsageState getState(Context c, String packageName) {
        JSONObject all = readStates(prefs(c));
        return AppUsageState.fromJson(all.optJSONObject(packageName));
    }

    public static synchronized void saveState(Context c, String packageName, AppUsageState state) {
        SharedPreferences p = prefs(c);
        JSONObject all = readStates(p);
        try {
            all.put(packageName, state.toJson());
            p.edit().putString(KEY_STATES, all.toString()).apply();
        } catch (JSONException ignored) { }
    }

    private static JSONObject readStates(SharedPreferences p) {
        try {
            return new JSONObject(p.getString(KEY_STATES, "{}"));
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    /** Persist a completed foreground session in a bounded, local-only history. */
    public static synchronized void recordSession(Context c, String packageName,
            long startWallMs, long endWallMs, long actualMs, long weightedMs) {
        if (packageName == null || packageName.isEmpty() || actualMs <= 0L) return;
        SharedPreferences p = prefs(c);
        JSONArray old;
        try {
            old = new JSONArray(p.getString(KEY_SESSION_HISTORY, "[]"));
        } catch (Exception e) {
            old = new JSONArray();
        }
        String sessionId = packageName + ":" + Math.max(0L, startWallMs);
        // Recovery may retry after a crash between history write and checkpoint removal.
        // The stable session key makes that close operation idempotent.
        for (int i = 0; i < old.length(); i++) {
            JSONObject previous = old.optJSONObject(i);
            if (previous != null && sessionId.equals(previous.optString("sessionId", ""))) {
                return;
            }
        }
        JSONArray next = new JSONArray();
        JSONObject item = new JSONObject();
        try {
            item.put("sessionId", sessionId);
            item.put("packageName", packageName);
            item.put("startWallMs", Math.max(0L, startWallMs));
            item.put("endWallMs", Math.max(startWallMs, endWallMs));
            item.put("actualMs", Math.max(0L, actualMs));
            item.put("weightedMs", Math.max(0L, weightedMs));
            int first = Math.max(0, old.length() - (MAX_SESSION_HISTORY - 1));
            for (int i = first; i < old.length(); i++) {
                JSONObject previous = old.optJSONObject(i);
                if (previous != null) next.put(previous);
            }
            next.put(item);
            p.edit().putString(KEY_SESSION_HISTORY, next.toString()).apply();
        } catch (JSONException ignored) { }
    }

    /** Persist an in-progress session checkpoint so abrupt service death does not erase it. */
    public static synchronized void saveActiveSession(Context c, String packageName,
            long startWallMs, long actualMs, long weightedMs) {
        if (packageName == null || packageName.isEmpty() || startWallMs <= 0L) return;
        JSONObject item = new JSONObject();
        try {
            item.put("packageName", packageName);
            item.put("startWallMs", startWallMs);
            item.put("actualMs", Math.max(0L, actualMs));
            item.put("weightedMs", Math.max(0L, weightedMs));
            item.put("checkpointWallMs", System.currentTimeMillis());
            prefs(c).edit().putString(KEY_ACTIVE_SESSION, item.toString()).apply();
        } catch (JSONException ignored) { }
    }

    /** Returns the persisted in-progress session, or null when no checkpoint exists. */
    public static synchronized JSONObject getActiveSession(Context c) {
        try {
            String raw = prefs(c).getString(KEY_ACTIVE_SESSION, null);
            return raw == null ? null : new JSONObject(raw);
        } catch (Exception e) {
            return null;
        }
    }

    public static synchronized void clearActiveSession(Context c) {
        prefs(c).edit().remove(KEY_ACTIVE_SESSION).apply();
    }

    /** Close a recovered session using its last durable checkpoint. */
    public static synchronized void recoverOrphanedSession(Context c) {
        JSONObject active = getActiveSession(c);
        if (active == null) return;
        String pkg = active.optString("packageName", "");
        long start = active.optLong("startWallMs", 0L);
        long actual = Math.max(0L, active.optLong("actualMs", 0L));
        long weighted = Math.max(0L, active.optLong("weightedMs", 0L));
        long checkpoint = active.optLong("checkpointWallMs", start);
        if (!pkg.isEmpty() && actual > 0L) {
            // The end is the last durable checkpoint; no unobserved time is fabricated.
            recordSession(c, pkg, start, Math.max(start, checkpoint), actual, weighted);
        }
        clearActiveSession(c);
    }

    /** Returns a defensive copy of the newest completed sessions, newest first. */
    public static synchronized JSONArray getRecentSessions(Context c, int requested) {
        JSONArray stored;
        try {
            stored = new JSONArray(prefs(c).getString(KEY_SESSION_HISTORY, "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
        JSONArray result = new JSONArray();
        int count = Math.max(0, Math.min(requested, stored.length()));
        for (int i = stored.length() - 1; i >= stored.length() - count; i--) {
            JSONObject item = stored.optJSONObject(i);
            if (item != null) result.put(item);
        }
        return result;
    }

    public static synchronized long getWeeklyUsedMs(Context c) {
        return prefs(c).getLong(KEY_WEEKLY_USED, 0L);
    }

    public static synchronized long getWeeklyLimitMs(Context c) {
        return prefs(c).getLong(KEY_WEEKLY_LIMIT, 40L * 60L * 60L * 1000L);
    }

    public static synchronized long getPendingWeeklyLimitMs(Context c) {
        return prefs(c).getLong(KEY_PENDING_LIMIT, getWeeklyLimitMs(c));
    }

    /** Apply one actual-usage tick atomically to app state and the shared weekly budget. */
    public static synchronized UsageAccounting.Result applyUsageTick(Context c, String packageName,
            AppUsageState state, long elapsedActualMs) {
        long used = getWeeklyUsedMs(c);
        long limit = getWeeklyLimitMs(c);
        UsageAccounting.Result result = UsageAccounting.apply(
            state, elapsedActualMs, used, limit, CYCLE_LIMIT_MS);
        state.weeklyContributionMs += result.acceptedWeightedMs;
        // The daily limit counts all real use, including time after a finished 5-hour cycle.
        state.addDailyUse(LocalDay.key(System.currentTimeMillis()), elapsedActualMs);
        SharedPreferences p = prefs(c);
        JSONObject all = readStates(p);
        try {
            all.put(packageName, state.toJson());
            // Persist per-app state and global weekly total in one editor transaction.
            p.edit()
                .putString(KEY_STATES, all.toString())
                .putLong(KEY_WEEKLY_USED, result.weeklyUsedMs)
                .apply();
        } catch (JSONException ignored) {
            // Do not update the global total if the per-app state could not be serialized.
        }
        return result;
    }

    /** Changes made after a weekly reset take effect in the current week; otherwise next week. */
    public static synchronized boolean setWeeklyLimitHours(Context c, double hours) {
        if (Double.isNaN(hours) || Double.isInfinite(hours) || hours < 1.0d || hours > 168.0d) {
            return false;
        }
        long value = Math.round(hours * 60d * 60d * 1000d);
        SharedPreferences p = prefs(c);
        p.edit().putLong(KEY_PENDING_LIMIT, value).apply();
        if (p.getLong(KEY_WEEKLY_USED, 0L) == 0L) {
            p.edit().putLong(KEY_WEEKLY_LIMIT, value).apply();
        }
        return true;
    }

    public static synchronized int getResetDay(Context c) {
        return prefs(c).getInt(KEY_RESET_DAY, Calendar.MONDAY);
    }

    public static synchronized int getResetHour(Context c) {
        return prefs(c).getInt(KEY_RESET_HOUR, 0);
    }

    public static synchronized int getResetMinute(Context c) {
        return prefs(c).getInt(KEY_RESET_MINUTE, 0);
    }

    public static synchronized long getNextResetMs(Context c) {
        SharedPreferences p = prefs(c);
        long existing = p.getLong(KEY_NEXT_RESET, 0L);
        if (existing > 0L) return existing;
        long calculated = calculateNextReset(c, System.currentTimeMillis());
        p.edit().putLong(KEY_NEXT_RESET, calculated).apply();
        return calculated;
    }

    /** Recalculate the next wall-clock boundary after a time, date, or timezone change. */
    public static synchronized void recalculateNextReset(Context c) {
        SharedPreferences p = prefs(c);
        long next = calculateNextReset(c, System.currentTimeMillis());
        p.edit().putLong(KEY_NEXT_RESET, next).apply();
    }

    /** A device reboot guarantees an app is no longer in its previous foreground session. */
    public static synchronized void markWaitingCyclesLeftAfterReboot(Context c) {
        SharedPreferences p = prefs(c);
        JSONObject all = readStates(p);
        Iterator<String> keys = all.keys();
        boolean changed = false;
        while (keys.hasNext()) {
            String key = keys.next();
            AppUsageState state = AppUsageState.fromJson(all.optJSONObject(key));
            if (state.waitingForReopen && !state.leftAfterCycle) {
                state.leftAfterCycle = true;
                try {
                    all.put(key, state.toJson());
                    changed = true;
                } catch (JSONException ignored) { }
            }
        }
        if (changed) p.edit().putString(KEY_STATES, all.toString()).apply();
    }

    public static synchronized boolean setResetSchedule(Context c, int dayOfWeek, int hour, int minute) {
        if (!WeeklyResetSchedule.isValid(dayOfWeek, hour, minute)) return false;
        long nextReset = calculateNextReset(dayOfWeek, hour, minute, System.currentTimeMillis());
        prefs(c).edit()
            .putInt(KEY_RESET_DAY, dayOfWeek)
            .putInt(KEY_RESET_HOUR, hour)
            .putInt(KEY_RESET_MINUTE, minute)
            .putLong(KEY_NEXT_RESET, nextReset)
            .apply();
        return true;
    }

    private static long calculateNextReset(Context c, long now) {
        return calculateNextReset(getResetDay(c), getResetHour(c), getResetMinute(c), now);
    }

    private static long calculateNextReset(int day, int hour, int minute, long now) {
        return WeeklyResetSchedule.next(day, hour, minute, now);
    }

    /** Returns true if one or more scheduled reset boundaries have passed. */
    public static synchronized boolean ensureWeeklyReset(Context c) {
        long now = System.currentTimeMillis();
        long next = getNextResetMs(c);
        if (now < next) return false;
        performWeeklyReset(c, now);
        return true;
    }

    public static synchronized void performWeeklyReset(Context c, long now) {
        SharedPreferences p = prefs(c);
        JSONObject all = readStates(p);
        Iterator<String> keys = all.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            AppUsageState s = AppUsageState.fromJson(all.optJSONObject(key));
            s.weeklyContributionMs = 0L;
            try { all.put(key, s.toJson()); } catch (JSONException ignored) { }
        }
        long newNext = calculateNextReset(c, now + 1000L);
        p.edit()
            .putString(KEY_STATES, all.toString())
            .putLong(KEY_WEEKLY_USED, 0L)
            .putLong(KEY_WEEKLY_LIMIT, p.getLong(KEY_PENDING_LIMIT, p.getLong(KEY_WEEKLY_LIMIT, 40L * 60L * 60L * 1000L)))
            .putLong(KEY_LAST_RESET, now)
            .putLong(KEY_NEXT_RESET, newNext)
            .apply();
    }

    public static boolean isWeeklyLocked(Context c) {
        return getWeeklyUsedMs(c) >= getWeeklyLimitMs(c);
    }

    /** Remembers that the user wants monitoring on, so it can resume after a reboot. */
    public static synchronized void setMonitorEnabled(Context c, boolean enabled) {
        prefs(c).edit().putBoolean(KEY_MONITOR_ENABLED, enabled).apply();
    }

    public static synchronized boolean isMonitorEnabled(Context c) {
        return prefs(c).getBoolean(KEY_MONITOR_ENABLED, false);
    }

    private static JSONObject readDailyLimits(SharedPreferences p) {
        try {
            return new JSONObject(p.getString(KEY_DAILY_LIMITS, "{}"));
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    /** Daily limit of one app in minutes; 0 means no daily limit. */
    public static synchronized int getDailyLimitMinutes(Context c, String packageName) {
        return Math.max(0, readDailyLimits(prefs(c)).optInt(packageName, 0));
    }

    public static synchronized boolean setDailyLimitMinutes(Context c, String packageName, int minutes) {
        if (packageName == null || packageName.isEmpty() || minutes < 0 || minutes > 1440) return false;
        SharedPreferences p = prefs(c);
        JSONObject all = readDailyLimits(p);
        try {
            if (minutes == 0) all.remove(packageName); else all.put(packageName, minutes);
        } catch (JSONException e) {
            return false;
        }
        p.edit().putString(KEY_DAILY_LIMITS, all.toString()).apply();
        return true;
    }

    public static synchronized BlockSchedule getSchedule(Context c) {
        SharedPreferences p = prefs(c);
        return new BlockSchedule(p.getBoolean(KEY_SCHEDULE_ENABLED, false),
            p.getInt(KEY_SCHEDULE_START, 22 * 60), p.getInt(KEY_SCHEDULE_END, 5 * 60),
            p.getInt(KEY_SCHEDULE_DAYS, BlockSchedule.ALL_DAYS));
    }

    public static synchronized void setSchedule(Context c, BlockSchedule s) {
        prefs(c).edit().putBoolean(KEY_SCHEDULE_ENABLED, s.enabled)
            .putInt(KEY_SCHEDULE_START, s.startMinute).putInt(KEY_SCHEDULE_END, s.endMinute)
            .putInt(KEY_SCHEDULE_DAYS, s.days).apply();
    }

    public static synchronized int getEmergencyRemaining(Context c) {
        SharedPreferences p = prefs(c);
        return EmergencyPass.remaining(p.getInt(KEY_EMERGENCY_DAY, 0),
            p.getInt(KEY_EMERGENCY_COUNT, 0), LocalDay.key(System.currentTimeMillis()));
    }

    /** Opens one app for five minutes; false when today's passes are used up. */
    public static synchronized boolean useEmergencyPass(Context c, String packageName) {
        int left = getEmergencyRemaining(c);
        if (left <= 0 || packageName == null) return false;
        long now = System.currentTimeMillis();
        prefs(c).edit().putInt(KEY_EMERGENCY_DAY, LocalDay.key(now))
            .putInt(KEY_EMERGENCY_COUNT, EmergencyPass.MAX_PER_DAY - left + 1)
            .putString(KEY_EMERGENCY_PACKAGE, packageName)
            .putLong(KEY_EMERGENCY_UNTIL, now + EmergencyPass.DURATION_MS).apply();
        return true;
    }

    /** Collects the stored limits for one app and decides whether it is locked now. */
    public static synchronized LockPolicy.Decision evaluateLock(Context c, String packageName,
            AppUsageState state) {
        SharedPreferences p = prefs(c);
        LockPolicy.Input in = new LockPolicy.Input();
        in.nowMs = System.currentTimeMillis();
        in.weeklyUsedMs = getWeeklyUsedMs(c);
        in.weeklyLimitMs = getWeeklyLimitMs(c);
        in.weeklyResetMs = getNextResetMs(c);
        in.streakMs = state.streakMs;
        in.dailyUsedMs = state.dailyUsedOn(LocalDay.key(in.nowMs));
        in.dailyLimitMs = getDailyLimitMinutes(c, packageName) * 60_000L;
        in.nextMidnightMs = LocalDay.nextMidnight(in.nowMs);
        BlockSchedule schedule = getSchedule(c);
        in.scheduleUntilMs = schedule.activeUntil(in.nowMs);
        in.scheduleNextStartMs = schedule.nextStart(in.nowMs);
        if (packageName.equals(p.getString(KEY_EMERGENCY_PACKAGE, null))) {
            in.emergencyUntilMs = EmergencyPass.validUntil(
                p.getLong(KEY_EMERGENCY_UNTIL, 0L), in.nowMs);
        }
        return LockPolicy.evaluate(in);
    }

    public static synchronized boolean hasPin(Context c) {
        return prefs(c).contains(KEY_PIN_HASH);
    }

    public static synchronized boolean setPin(Context c, String pin) {
        if (!PinHasher.isValidPin(pin)) return false;
        byte[] salt = PinHasher.newSalt();
        prefs(c).edit().putString(KEY_PIN_SALT, encode(salt))
            .putString(KEY_PIN_HASH, encode(PinHasher.hash(pin, salt)))
            .remove(KEY_PIN_FAILURES).remove(KEY_PIN_BLOCKED_UNTIL).apply();
        return true;
    }

    public static synchronized void clearPin(Context c) {
        prefs(c).edit().remove(KEY_PIN_HASH).remove(KEY_PIN_SALT)
            .remove(KEY_PIN_FAILURES).remove(KEY_PIN_BLOCKED_UNTIL).apply();
    }

    /** Time left before another PIN attempt is allowed; 0 when one is allowed now. */
    public static synchronized long getPinBlockMs(Context c) {
        long left = prefs(c).getLong(KEY_PIN_BLOCKED_UNTIL, 0L) - System.currentTimeMillis();
        return left > 0L && left <= PIN_BLOCK_MS ? left : 0L;
    }

    /** Checks the PIN and pauses further attempts after five wrong ones in a row. */
    public static synchronized boolean verifyPin(Context c, String pin) {
        SharedPreferences p = prefs(c);
        String hash = p.getString(KEY_PIN_HASH, null);
        String salt = p.getString(KEY_PIN_SALT, null);
        if (hash == null || salt == null || getPinBlockMs(c) > 0L) return false;
        if (PinHasher.matches(pin, decode(salt), decode(hash))) {
            p.edit().remove(KEY_PIN_FAILURES).remove(KEY_PIN_BLOCKED_UNTIL).apply();
            return true;
        }
        int failures = p.getInt(KEY_PIN_FAILURES, 0) + 1;
        SharedPreferences.Editor e = p.edit();
        if (failures >= PIN_ATTEMPTS) {
            e.remove(KEY_PIN_FAILURES)
                .putLong(KEY_PIN_BLOCKED_UNTIL, System.currentTimeMillis() + PIN_BLOCK_MS);
        } else {
            e.putInt(KEY_PIN_FAILURES, failures);
        }
        e.apply();
        return false;
    }

    private static String encode(byte[] value) {
        return android.util.Base64.encodeToString(value, android.util.Base64.NO_WRAP);
    }

    private static byte[] decode(String value) {
        return android.util.Base64.decode(value, android.util.Base64.NO_WRAP);
    }

    public static synchronized boolean isIslandEnabled(Context c) {
        return prefs(c).getBoolean(KEY_ISLAND_ENABLED, true);
    }

    public static synchronized void setIslandEnabled(Context c, boolean enabled) {
        prefs(c).edit().putBoolean(KEY_ISLAND_ENABLED, enabled).apply();
    }

    public static synchronized int getIslandOffsetX(Context c) {
        return prefs(c).getInt(KEY_ISLAND_X, 0);
    }

    public static synchronized int getIslandOffsetY(Context c) {
        return prefs(c).getInt(KEY_ISLAND_Y, 0);
    }

    public static synchronized void setIslandOffset(Context c, int xDp, int yDp) {
        prefs(c).edit().putInt(KEY_ISLAND_X, xDp).putInt(KEY_ISLAND_Y, yDp).apply();
    }

    /** Countdown text: 1:05:09 above an hour, 05:09 below it. */
    public static String formatCountdown(long millis) {
        long s = Math.max(0L, millis) / 1000L;
        return s >= 3600L
            ? String.format(java.util.Locale.US, "%d:%02d:%02d", s / 3600L, s % 3600L / 60L, s % 60L)
            : String.format(java.util.Locale.US, "%02d:%02d", s / 60L, s % 60L);
    }

    public static String formatDuration(long millis) {
        long minutes = Math.max(0L, millis) / 60000L;
        long hours = minutes / 60L;
        long mins = minutes % 60L;
        return String.format(java.util.Locale.getDefault(), "%d j %02d m", hours, mins);
    }

    public static String formatShortDuration(long millis) {
        long seconds = Math.max(0L, millis) / 1000L;
        long hours = seconds / 3600L;
        long minutes = (seconds % 3600L) / 60L;
        return String.format(java.util.Locale.getDefault(), "%02d:%02d", hours, minutes);
    }

    public static String formatResetDate(Context c) {
        java.text.DateFormat f = java.text.DateFormat.getDateTimeInstance(
            java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT);
        return f.format(getNextResetMs(c));
    }
}
