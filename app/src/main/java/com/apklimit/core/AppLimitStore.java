package com.apklimit.core;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Calendar;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import java.util.TimeZone;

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

    public static synchronized Map<String, AppUsageState> getAllStates(Context c) {
        JSONObject all = readStates(prefs(c));
        Map<String, AppUsageState> out = new HashMap<>();
        Iterator<String> keys = all.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            out.put(key, AppUsageState.fromJson(all.optJSONObject(key)));
        }
        return out;
    }

    private static JSONObject readStates(SharedPreferences p) {
        try {
            return new JSONObject(p.getString(KEY_STATES, "{}"));
        } catch (Exception e) {
            return new JSONObject();
        }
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

    /** Add weighted time to the shared weekly budget and the originating app's contribution. */
    public static synchronized long addWeeklyUsage(Context c, String packageName, long weightedMs) {
        AppUsageState state = getState(c, packageName);
        return addWeeklyUsage(c, packageName, weightedMs, state);
    }

    public static synchronized long addWeeklyUsage(Context c, String packageName, long weightedMs, AppUsageState currentState) {
        if (weightedMs <= 0L) return getWeeklyUsedMs(c);
        SharedPreferences p = prefs(c);
        long next = p.getLong(KEY_WEEKLY_USED, 0L) + weightedMs;
        currentState.weeklyContributionMs += weightedMs;
        saveState(c, packageName, currentState);
        p.edit().putLong(KEY_WEEKLY_USED, next).apply();
        return next;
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

    public static synchronized long getLastResetMs(Context c) {
        return prefs(c).getLong(KEY_LAST_RESET, 0L);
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

    public static synchronized void setResetSchedule(Context c, int dayOfWeek, int hour, int minute) {
        SharedPreferences p = prefs(c);
        p.edit()
            .putInt(KEY_RESET_DAY, dayOfWeek)
            .putInt(KEY_RESET_HOUR, Math.max(0, Math.min(23, hour)))
            .putInt(KEY_RESET_MINUTE, Math.max(0, Math.min(59, minute)))
            .putLong(KEY_NEXT_RESET, calculateNextReset(dayOfWeek, hour, minute, System.currentTimeMillis()))
            .apply();
    }

    private static long calculateNextReset(Context c, long now) {
        return calculateNextReset(getResetDay(c), getResetHour(c), getResetMinute(c), now);
    }

    private static long calculateNextReset(int day, int hour, int minute, long now) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(now);
        cal.set(Calendar.HOUR_OF_DAY, Math.max(0, Math.min(23, hour)));
        cal.set(Calendar.MINUTE, Math.max(0, Math.min(59, minute)));
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        int currentDay = cal.get(Calendar.DAY_OF_WEEK);
        int delta = (day - currentDay + 7) % 7;
        if (delta == 0 && cal.getTimeInMillis() <= now) delta = 7;
        cal.add(Calendar.DAY_OF_YEAR, delta);
        return cal.getTimeInMillis();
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
