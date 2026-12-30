package com.apklimit.service;

import android.app.AppOpsManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;
import android.util.Log;

import com.apklimit.MainActivity;
import com.apklimit.core.AppLimitStore;
import com.apklimit.core.AppUsageState;
import com.apklimit.core.BlockSchedule;
import com.apklimit.core.EmergencyPass;
import com.apklimit.core.ForegroundTracker;
import com.apklimit.core.LocalDay;
import com.apklimit.core.LockPolicy;
import com.apklimit.core.ProgressiveCalculator;
import com.apklimit.core.UsageAccounting;
import com.apklimit.island.IslandContent;
import com.apklimit.island.IslandController;
import com.apklimit.island.IslandNotices;
import com.apklimit.lock.LockOverlay;

import java.util.Locale;
import java.util.Set;

/**
 * Explicit foreground monitor based on UsageStats events. It reads package/activity
 * transition metadata only; no accessibility tree, screen text, screenshots, or network.
 */
public class AppMonitorService extends Service {
    public static final String ACTION_STOP = "com.apklimit.action.STOP_MONITOR";
    private static final String TAG = "ApkLimit";
    private static final String CHANNEL_ID = "apk_limit_monitor";
    private static final int NOTIFICATION_ID = 4101;
    private static final long TICK_MS = 1000L;
    /** How far back to look for the app that is already open when monitoring starts. */
    private static final long INITIAL_LOOKBACK_MS = 6L * 60L * 60L * 1000L;
    /** Ticks without any known foreground app before the lock is taken down. */
    private static final int LOST_FOREGROUND_TICKS = 3;
    private static final int GREEN = 0xFF86EFAC;
    private static final int YELLOW = 0xFFFCD34D;
    private static final int RED = 0xFFF87171;
    private static volatile boolean running = false;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ForegroundEventDeduplicator eventDeduplicator = new ForegroundEventDeduplicator(256);
    private final ForegroundTracker tracker = new ForegroundTracker();
    private final IslandNotices notices = new IslandNotices();
    private UsageStatsManager usageStatsManager;
    private IslandController island;
    private LockOverlay lock;
    private BroadcastReceiver screenReceiver;

    private String activePackage;
    private String activeLabel = "";
    private Drawable activeIcon;
    private long lastQueryWall;
    private long lastTickElapsed;
    private int lostTicks;
    private long activeSessionStartWallMs;
    private long activeSessionActualMs;
    private long activeSessionWeightedMs;
    private String notificationText = "";

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            pollUsageEvents();
            if (running) handler.postDelayed(this, TICK_MS);
        }
    };

    public static boolean isRunning() {
        return running;
    }

    /** Resumes monitoring after a reboot or app update, only if the user had it switched on. */
    static void resumeIfEnabled(Context context) {
        if (!AppLimitStore.isMonitorEnabled(context) || running) return;
        try {
            context.startForegroundService(new Intent(context, AppMonitorService.class));
        } catch (RuntimeException e) {
            Log.w(TAG, "Monitoring could not resume in the background", e);
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        usageStatsManager = (UsageStatsManager) getSystemService(USAGE_STATS_SERVICE);
        island = new IslandController(this, this::openDashboard);
        lock = new LockOverlay(this, new LockOverlay.Listener() {
            @Override public void onGoHome() { goHome(); }
            @Override public void onEmergencyGranted(String packageName) {
                lock.hide();
                switchForeground(packageName);
            }
        });
        createNotificationChannel();
        registerScreenReceiver();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // Android kills an app whose foreground service stops before calling startForeground.
        try {
            startAsForeground();
        } catch (RuntimeException e) {
            Log.w(TAG, "Foreground service was refused", e);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            AppLimitStore.setMonitorEnabled(this, false);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!hasRequiredAccess()) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (running) return START_STICKY;
        running = true;
        long now = System.currentTimeMillis();
        lastQueryWall = Math.max(0L, now - INITIAL_LOOKBACK_MS);
        readEvents(lastQueryWall, now);
        lastQueryWall = now;
        reconcileCheckpoint(tracker.current(now));
        lastTickElapsed = SystemClock.elapsedRealtime();
        handler.removeCallbacks(ticker);
        handler.post(ticker);
        WeeklyResetReceiver.scheduleNext(this);
        return START_STICKY;
    }

    /** Closes a session left over from a killed service unless the same app is still open. */
    private void reconcileCheckpoint(String foreground) {
        org.json.JSONObject checkpoint = AppLimitStore.getActiveSession(this);
        if (checkpoint == null) return;
        String pkg = checkpoint.optString("packageName", "");
        boolean resumable = pkg.equals(foreground)
            && AppLimitStore.getSelectedPackages(this).contains(pkg)
            && !AppLimitStore.evaluateLock(this, pkg, AppLimitStore.getState(this, pkg)).locked();
        if (!resumable) AppLimitStore.recoverOrphanedSession(this);
    }

    private boolean hasRequiredAccess() {
        if (usageStatsManager == null || !Settings.canDrawOverlays(this)) return false;
        AppOpsManager appOps = (AppOpsManager) getSystemService(APP_OPS_SERVICE);
        return appOps != null && appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
            android.os.Process.myUid(), getPackageName()) == AppOpsManager.MODE_ALLOWED;
    }

    private void startAsForeground() {
        notificationText = idleNotificationText();
        Notification notification = buildNotification(notificationText);
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    private Notification buildNotification(String text) {
        Intent open = new Intent(this, MainActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent contentIntent = PendingIntent.getActivity(this, 4102, open,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle("APK Limit aktif")
            .setContentText(text)
            .setContentIntent(contentIntent)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build();
    }

    private String idleNotificationText() {
        return "Memantau " + AppLimitStore.getSelectedPackages(this).size() + " aplikasi terpilih";
    }

    private void updateNotification(String text) {
        if (text.equals(notificationText)) return;
        notificationText = text;
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager != null) manager.notify(NOTIFICATION_ID, buildNotification(text));
    }

    private void createNotificationChannel() {
        NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
            "Pemantauan APK Limit", NotificationManager.IMPORTANCE_LOW);
        channel.setDescription("Menunjukkan bahwa pemantauan aplikasi APK Limit sedang aktif.");
        channel.setShowBadge(false);
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager != null) manager.createNotificationChannel(channel);
    }

    private void registerScreenReceiver() {
        screenReceiver = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                // Account the last measured interval while the display was interactive.
                tickUsage();
                pauseActivePackage();
                tracker.clear();
            }
        };
        IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(screenReceiver, filter);
        }
    }

    private void pollUsageEvents() {
        if (!hasRequiredAccess()) {
            stopSelf();
            return;
        }
        if (AppLimitStore.ensureWeeklyReset(this)) {
            WeeklyResetReceiver.scheduleNext(this);
        }
        PowerManager power = (PowerManager) getSystemService(POWER_SERVICE);
        if (power != null && !power.isInteractive()) {
            pauseActivePackage();
            return;
        }

        long nowWall = System.currentTimeMillis();
        // UsageEvents timestamps use wall-clock time. If the user changes the clock
        // backwards, discard the old dedupe watermark so fresh events are not blocked.
        if (nowWall < lastQueryWall) {
            eventDeduplicator.reset();
            lastQueryWall = nowWall;
        }
        readEvents(Math.max(0L, lastQueryWall - 1000L), nowWall);
        lastQueryWall = nowWall;

        String foreground = tracker.current(nowWall);
        if (foreground == null) {
            tickUsage();
            pauseActivePackage();
            if (lock.isShowing() && ++lostTicks >= LOST_FOREGROUND_TICKS) lock.hide();
            return;
        }
        lostTicks = 0;
        // Attribute the final interval to the app that was in front before the switch.
        if (!foreground.equals(activePackage)) {
            tickUsage();
            switchForeground(foreground);
        }
        tickUsage();
    }

    private void readEvents(long from, long to) {
        if (usageStatsManager == null || to <= from) return;
        UsageEvents events;
        try {
            events = usageStatsManager.queryEvents(from, to);
        } catch (RuntimeException e) {
            Log.w(TAG, "Usage events are not available", e);
            return;
        }
        if (events == null) return;
        UsageEvents.Event event = new UsageEvents.Event();
        while (events.getNextEvent(event)) {
            String pkg = event.getPackageName();
            // The class is part of the key: two screens of one app can change in the same ms.
            if (!eventDeduplicator.shouldProcess(event.getTimeStamp(),
                pkg + "/" + event.getClassName(), event.getEventType())) continue;
            tracker.onEvent(event.getTimeStamp(), pkg, event.getClassName(), event.getEventType());
        }
    }

    /** Confirm the selected app left foreground and returned after its 5-hour cycle ended. */
    private boolean hasLeaveAndReopenEvent(String packageName, long completedAtWallMs) {
        if (completedAtWallMs <= 0L || usageStatsManager == null) return false;
        UsageEvents events;
        try {
            events = usageStatsManager.queryEvents(completedAtWallMs, System.currentTimeMillis());
        } catch (RuntimeException e) {
            return false;
        }
        if (events == null) return false;
        boolean leftApp = false;
        UsageEvents.Event event = new UsageEvents.Event();
        while (events.getNextEvent(event)) {
            if (event.getEventType() != ForegroundTracker.ACTIVITY_RESUMED) continue;
            if (!packageName.equals(event.getPackageName())) leftApp = true;
            else if (leftApp) return true;
        }
        return false;
    }

    private void switchForeground(String packageName) {
        if (packageName == null || packageName.equals(activePackage)) return;
        long nowWall = System.currentTimeMillis();
        pauseActivePackage();
        lastTickElapsed = SystemClock.elapsedRealtime();

        Set<String> selected = AppLimitStore.getSelectedPackages(this);
        if (!selected.contains(packageName) || packageName.equals(getPackageName())) {
            lock.hide();
            updateNotification(idleNotificationText());
            return;
        }

        AppUsageState state = AppLimitStore.getState(this, packageName);
        LockPolicy.Decision decision = AppLimitStore.evaluateLock(this, packageName, state);
        if (decision.locked()) {
            showLock(packageName, decision);
            return;
        }
        lock.hide();

        if (state.waitingForReopen) {
            if (state.leftAfterCycle || hasLeaveAndReopenEvent(packageName, state.cycleCompletedWallMs)) {
                state.waitingForReopen = false;
                state.leftAfterCycle = false;
                state.cycleCompletedWallMs = 0L;
                state.cycleActualMs = 0L;
                state.streakMs = 0L;
            }
        } else if (state.lastUseEndWallMs > 0L
                && nowWall - state.lastUseEndWallMs >= AppLimitStore.STREAK_RESET_GAP_MS) {
            state.streakMs = 0L;
        }
        AppLimitStore.saveState(this, packageName, state);
        openSession(packageName, nowWall);
        activePackage = packageName;
        activeLabel = appLabel(packageName);
        activeIcon = appIcon(packageName);
        notices.reset();
        updateIsland(state, AppLimitStore.evaluateLock(this, packageName, state));
    }

    /** Continues the stored checkpoint of the same app, or starts a new session. */
    private void openSession(String packageName, long nowWall) {
        activeSessionStartWallMs = nowWall;
        activeSessionActualMs = 0L;
        activeSessionWeightedMs = 0L;
        org.json.JSONObject checkpoint = AppLimitStore.getActiveSession(this);
        if (checkpoint == null) return;
        if (packageName.equals(checkpoint.optString("packageName", ""))) {
            activeSessionStartWallMs = checkpoint.optLong("startWallMs", nowWall);
            activeSessionActualMs = Math.max(0L, checkpoint.optLong("actualMs", 0L));
            activeSessionWeightedMs = Math.max(0L, checkpoint.optLong("weightedMs", 0L));
        } else {
            AppLimitStore.recoverOrphanedSession(this);
        }
    }

    private void tickUsage() {
        if (activePackage == null) return;
        long now = SystemClock.elapsedRealtime();
        long elapsed = Math.max(0L, now - lastTickElapsed);
        lastTickElapsed = now;
        if (elapsed == 0L) return;

        AppUsageState state = AppLimitStore.getState(this, activePackage);
        state.lastUseEndWallMs = System.currentTimeMillis();
        UsageAccounting.Result accounting = AppLimitStore.applyUsageTick(
            this, activePackage, state, elapsed);
        if (accounting.countedActualMs > 0L) {
            activeSessionActualMs += accounting.countedActualMs;
            activeSessionWeightedMs += accounting.acceptedWeightedMs;
            AppLimitStore.saveActiveSession(this, activePackage, activeSessionStartWallMs,
                activeSessionActualMs, activeSessionWeightedMs);
        }
        if (accounting.cycleCompleted) {
            state.cycleCompletedWallMs = System.currentTimeMillis();
            AppLimitStore.saveState(this, activePackage, state);
        }

        LockPolicy.Decision decision = AppLimitStore.evaluateLock(this, activePackage, state);
        if (decision.locked()) {
            String blocked = activePackage;
            pauseActivePackage();
            showLock(blocked, decision);
            return;
        }
        if (accounting.cycleCompleted && AppLimitStore.isIslandEnabled(this)) {
            island.notice(content(state, decision), "Siklus 5 jam selesai",
                "Tutup lalu buka lagi untuk siklus baru");
            return;
        }
        updateIsland(state, decision);
    }

    private void pauseActivePackage() {
        if (activePackage == null) return;
        AppUsageState state = AppLimitStore.getState(this, activePackage);
        state.lastUseEndWallMs = System.currentTimeMillis();
        if (state.waitingForReopen) state.leftAfterCycle = true;
        AppLimitStore.saveState(this, activePackage, state);
        if (activeSessionStartWallMs > 0L && activeSessionActualMs > 0L) {
            AppLimitStore.recordSession(this, activePackage, activeSessionStartWallMs,
                Math.max(activeSessionStartWallMs, System.currentTimeMillis()),
                activeSessionActualMs, activeSessionWeightedMs);
        }
        AppLimitStore.clearActiveSession(this);
        activeSessionStartWallMs = 0L;
        activePackage = null;
        activeIcon = null;
        island.hide();
    }

    private void showLock(String packageName, LockPolicy.Decision decision) {
        boolean sameLock = lock.isShowing() && packageName.equals(lock.lockedPackage());
        if (sameLock) {
            lock.update(decision);
            return;
        }
        String label = appLabel(packageName);
        lock.show(packageName, label, appIcon(packageName), decision);
        updateNotification(label + " sedang dikunci");
        vibrate(180L);
    }

    private void updateIsland(AppUsageState state, LockPolicy.Decision decision) {
        updateNotification(activeLabel + ": sisa " + roughDuration(decision.remainingMs));
        double multiplier = ProgressiveCalculator.multiplierAt(state.streakMs);
        IslandNotices.Notice notice = notices.onTick(decision.remainingMs, multiplier);
        boolean warning = notice == IslandNotices.Notice.FIVE_MINUTES
            || notice == IslandNotices.Notice.ONE_MINUTE;
        if (warning && !decision.emergency) vibrate(60L);
        if (!AppLimitStore.isIslandEnabled(this)) {
            island.hide();
            return;
        }
        IslandContent content = content(state, decision);
        switch (notice) {
            case OPENED:
                island.notice(content, activeLabel, "Sisa " + roughDuration(decision.remainingMs)
                    + " sampai " + reasonText(decision.nextReason));
                break;
            case FIVE_MINUTES:
            case ONE_MINUTE:
                island.notice(content, decision.emergency ? "Buka darurat" : "Sebentar lagi terkunci",
                    "Sisa " + AppLimitStore.formatCountdown(decision.remainingMs));
                break;
            case MULTIPLIER_UP:
                island.notice(content, "Pemakaian kini dihitung " + formatMultiplier(multiplier),
                    "Istirahat 15 menit mengembalikannya ke 1,0x");
                break;
            default:
                island.show(content);
        }
    }

    private IslandContent content(AppUsageState state, LockPolicy.Decision decision) {
        IslandContent c = new IslandContent();
        c.appName = activeLabel;
        c.icon = activeIcon;
        c.time = AppLimitStore.formatCountdown(decision.remainingMs);
        c.timeCaption = decision.emergency ? "Buka darurat"
            : "Sampai " + reasonText(decision.nextReason);
        c.accent = decision.emergency || decision.remainingMs <= 60_000L ? RED
            : decision.remainingMs <= 5L * 60_000L ? YELLOW : GREEN;

        long weeklyUsed = AppLimitStore.getWeeklyUsedMs(this);
        long weeklyLimit = Math.max(1L, AppLimitStore.getWeeklyLimitMs(this));
        long dailyLimit = AppLimitStore.getDailyLimitMinutes(this, activePackage) * 60_000L;
        long dailyUsed = state.dailyUsedOn(LocalDay.key(System.currentTimeMillis()));
        if (dailyLimit > 0L) {
            c.row("Hari ini", AppLimitStore.formatDuration(dailyUsed) + " / "
                + AppLimitStore.formatDuration(dailyLimit), dailyUsed / (float) dailyLimit);
        }
        c.row("Kuota minggu ini", AppLimitStore.formatDuration(weeklyUsed) + " / "
            + AppLimitStore.formatDuration(weeklyLimit), weeklyUsed / (float) weeklyLimit);
        c.row("Siklus 5 jam", state.waitingForReopen ? "Selesai, buka ulang aplikasi"
                : AppLimitStore.formatDuration(state.cycleActualMs) + " / 5 j 00 m",
            state.waitingForReopen ? 1f : state.cycleActualMs / (float) AppLimitStore.CYCLE_LIMIT_MS);
        c.row("Pengali saat ini", formatMultiplier(
            ProgressiveCalculator.multiplierAt(state.streakMs)), -1f);
        BlockSchedule schedule = AppLimitStore.getSchedule(this);
        if (schedule.enabled) {
            c.row("Jam blokir", minuteText(schedule.startMinute) + " sampai "
                + minuteText(schedule.endMinute), -1f);
        }

        if (decision.emergency) {
            c.left = decision.remainingMs / (float) EmergencyPass.DURATION_MS;
        } else if (decision.nextReason == LockPolicy.Reason.DAILY) {
            c.left = 1f - dailyUsed / (float) dailyLimit;
        } else if (decision.nextReason == LockPolicy.Reason.SCHEDULE) {
            c.left = decision.remainingMs / (60f * 60_000f);
        } else {
            c.left = 1f - weeklyUsed / (float) weeklyLimit;
        }
        return c;
    }

    private static String reasonText(LockPolicy.Reason reason) {
        switch (reason) {
            case DAILY: return "batas harian";
            case SCHEDULE: return "jam blokir";
            default: return "batas mingguan";
        }
    }

    private static String minuteText(int minuteOfDay) {
        return String.format(Locale.US, "%02d.%02d", minuteOfDay / 60, minuteOfDay % 60);
    }

    private static String formatMultiplier(double value) {
        return String.format(Locale.US, "%.1f", value).replace('.', ',') + "x";
    }

    private static String roughDuration(long millis) {
        long minutes = Math.max(0L, millis) / 60_000L;
        if (minutes < 1L) return "kurang dari 1 menit";
        return minutes < 60L ? minutes + " menit" : minutes / 60L + " jam " + minutes % 60L + " menit";
    }

    private String appLabel(String packageName) {
        try {
            PackageManager pm = getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return packageName;
        }
    }

    private Drawable appIcon(String packageName) {
        try {
            return getPackageManager().getApplicationIcon(packageName);
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    private void vibrate(long millis) {
        Vibrator vibrator = (Vibrator) getSystemService(VIBRATOR_SERVICE);
        if (vibrator != null && vibrator.hasVibrator()) {
            vibrator.vibrate(VibrationEffect.createOneShot(millis, VibrationEffect.DEFAULT_AMPLITUDE));
        }
    }

    private void goHome() {
        Intent intent = new Intent(Intent.ACTION_MAIN);
        intent.addCategory(Intent.CATEGORY_HOME);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startSafely(intent);
    }

    private void openDashboard() {
        Intent open = new Intent(this, MainActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        startSafely(open);
    }

    private void startSafely(Intent intent) {
        try {
            startActivity(intent);
        } catch (RuntimeException e) {
            Log.w(TAG, "Activity could not be opened", e);
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        island.refreshPosition();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public void onDestroy() {
        running = false;
        handler.removeCallbacks(ticker);
        if (screenReceiver != null) unregisterReceiver(screenReceiver);
        if (activePackage != null) {
            // Only account the final interval if Android still confirms the same app
            // as foreground. This avoids charging time to a stale package when the
            // service is destroyed between two polling cycles.
            PowerManager power = (PowerManager) getSystemService(POWER_SERVICE);
            if (power != null && power.isInteractive()) {
                long nowWall = System.currentTimeMillis();
                readEvents(Math.max(0L, lastQueryWall - 1000L), nowWall);
                if (activePackage.equals(tracker.current(nowWall))) tickUsage();
            }
            pauseActivePackage();
        }
        island.hide();
        lock.hide();
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
}
