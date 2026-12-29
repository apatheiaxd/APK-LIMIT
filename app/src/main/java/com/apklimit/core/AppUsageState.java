package com.apklimit.core;

import org.json.JSONException;
import org.json.JSONObject;

/** Persisted state for one selected package. All duration fields are milliseconds. */
public final class AppUsageState {
    public long cycleActualMs;
    public long streakMs;
    public long lastUseEndWallMs;
    public long weeklyContributionMs;
    public long cycleCompletedWallMs;
    public boolean waitingForReopen;
    public boolean leftAfterCycle;

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("cycleActualMs", cycleActualMs);
        o.put("streakMs", streakMs);
        o.put("lastUseEndWallMs", lastUseEndWallMs);
        o.put("weeklyContributionMs", weeklyContributionMs);
        o.put("cycleCompletedWallMs", cycleCompletedWallMs);
        o.put("waitingForReopen", waitingForReopen);
        o.put("leftAfterCycle", leftAfterCycle);
        return o;
    }

    public static AppUsageState fromJson(JSONObject o) {
        AppUsageState s = new AppUsageState();
        if (o == null) return s;
        s.cycleActualMs = Math.max(0L, o.optLong("cycleActualMs", 0L));
        s.streakMs = Math.max(0L, o.optLong("streakMs", 0L));
        s.lastUseEndWallMs = Math.max(0L, o.optLong("lastUseEndWallMs", 0L));
        s.weeklyContributionMs = Math.max(0L, o.optLong("weeklyContributionMs", 0L));
        s.cycleCompletedWallMs = Math.max(0L, o.optLong("cycleCompletedWallMs", 0L));
        s.waitingForReopen = o.optBoolean("waitingForReopen", false);
        s.leftAfterCycle = o.optBoolean("leftAfterCycle", false);
        return s;
    }
}
