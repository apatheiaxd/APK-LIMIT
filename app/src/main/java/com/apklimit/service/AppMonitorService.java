package com.apklimit.service;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.pm.ServiceInfo;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.apklimit.MainActivity;
import com.apklimit.core.AppLimitStore;
import com.apklimit.core.AppUsageState;
import com.apklimit.core.ProgressiveCalculator;

import java.util.Set;

/**
 * Explicit foreground monitor based on UsageStats events. It reads package/activity
 * transition metadata only; no accessibility tree, screen text, screenshots, or network.
 */
public class AppMonitorService extends Service {
    public static final String ACTION_STOP = "com.apklimit.action.STOP_MONITOR";
    private static final String CHANNEL_ID = "apk_limit_monitor";
    private static final int NOTIFICATION_ID = 4101;
    private static volatile boolean running = false;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private UsageStatsManager usageStatsManager;
    private WindowManager windowManager;
    private String activePackage = null;
    private String detectedForegroundPackage = null;
    private long lastQueryWall = 0L;
    private long lastTickElapsed = 0L;
    private long lastPersistElapsed = 0L;

    private LinearLayout islandView;
    private TextView islandText;
    private boolean islandAdded = false;
    private LinearLayout lockOverlay;
    private TextView lockAppText;
    private TextView lockUsageText;
    private TextView lockResetText;
    private boolean lockOverlayAdded = false;
    private String blockedPackage = null;
    private BroadcastReceiver screenReceiver;

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            pollUsageEvents();
            handler.postDelayed(this, 1000L);
        }
    };

    public static boolean isRunning() {
        return running;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        usageStatsManager = (UsageStatsManager) getSystemService(USAGE_STATS_SERVICE);
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        createNotificationChannel();
        registerScreenReceiver();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!hasRequiredAccess()) {
            stopSelf();
            return START_NOT_STICKY;
        }
        startAsForeground();
        running = true;
        lastQueryWall = Math.max(0L, System.currentTimeMillis() - 10L * 60L * 1000L);
        detectedForegroundPackage = readForegroundPackage(lastQueryWall, System.currentTimeMillis());
        lastTickElapsed = SystemClock.elapsedRealtime();
        handler.removeCallbacks(ticker);
        handler.post(ticker);
        WeeklyResetReceiver.scheduleNext(this);
        return START_STICKY;
    }

    private boolean hasRequiredAccess() {
        if (usageStatsManager == null || !Settings.canDrawOverlays(this)) return false;
        try {
            android.app.AppOpsManager appOps = (android.app.AppOpsManager) getSystemService(APP_OPS_SERVICE);
            int mode = appOps.checkOpNoThrow(android.app.AppOpsManager.OPSTR_GET_USAGE_STATS,
                android.os.Process.myUid(), getPackageName());
            return mode == android.app.AppOpsManager.MODE_ALLOWED;
        } catch (Exception e) {
            return false;
        }
    }

    private void startAsForeground() {
        Intent open = new Intent(this, MainActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent contentIntent = PendingIntent.getActivity(this, 4102, open,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
            ? new Notification.Builder(this, CHANNEL_ID)
            : new Notification.Builder(this);
        Notification notification = builder
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle("APK Limit aktif")
            .setContentText("Memantau aplikasi terpilih secara lokal")
            .setContentIntent(contentIntent)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build();

        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                "APK Limit monitoring", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("Menunjukkan bahwa pemantauan aplikasi APK Limit sedang aktif.");
            channel.setShowBadge(false);
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) manager.createNotificationChannel(channel);
        }
    }

    private void registerScreenReceiver() {
        screenReceiver = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                if (intent == null) return;
                String action = intent.getAction();
                if (Intent.ACTION_SCREEN_OFF.equals(action)) {
                    pauseActivePackage();
                    detectedForegroundPackage = null;
                } else if (Intent.ACTION_SCREEN_ON.equals(action) || Intent.ACTION_USER_PRESENT.equals(action)) {
                    lastQueryWall = Math.max(0L, System.currentTimeMillis() - 5000L);
                }
            }
        };
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_USER_PRESENT);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(screenReceiver, filter, Context.RECEIVER_EXPORTED);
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
            sendResetBroadcast();
        }

        PowerManager power = (PowerManager) getSystemService(POWER_SERVICE);
        if (power != null && !power.isInteractive()) {
            pauseActivePackage();
            return;
        }

        long nowWall = System.currentTimeMillis();
        long queryStart = lastQueryWall > 0L ? Math.max(0L, lastQueryWall - 1000L)
            : Math.max(0L, nowWall - 60_000L);
        detectedForegroundPackage = readForegroundPackage(queryStart, nowWall,
            detectedForegroundPackage);
        lastQueryWall = nowWall;

        if (detectedForegroundPackage != null) {
            switchForeground(detectedForegroundPackage);
        } else if (activePackage != null) {
            pauseActivePackage();
        }

        tickUsage();
    }

    private String readForegroundPackage(long from, long to) {
        return readForegroundPackage(from, to, null);
    }

    private String readForegroundPackage(long from, long to, String initial) {
        if (usageStatsManager == null || to <= from) return initial;
        UsageEvents events;
        try {
            events = usageStatsManager.queryEvents(from, to);
        } catch (Exception e) {
            return initial;
        }
        if (events == null) return initial;
        String foreground = initial;
        UsageEvents.Event event = new UsageEvents.Event();
        while (events.hasNextEvent()) {
            events.getNextEvent(event);
            String pkg = event.getPackageName();
            if (pkg == null || pkg.isEmpty()) continue;
            int type = event.getEventType();
            if (isForegroundEvent(type)) {
                foreground = pkg;
            } else if (isBackgroundEvent(type) && pkg.equals(foreground)) {
                foreground = null;
            }
        }
        return foreground;
    }

    private boolean isForegroundEvent(int type) {
        return type == UsageEvents.Event.ACTIVITY_RESUMED
            || type == UsageEvents.Event.MOVE_TO_FOREGROUND;
    }

    private boolean isBackgroundEvent(int type) {
        return type == UsageEvents.Event.ACTIVITY_PAUSED
            || type == UsageEvents.Event.ACTIVITY_STOPPED
            || type == UsageEvents.Event.MOVE_TO_BACKGROUND;
    }

    private void sendResetBroadcast() {
        Intent reset = new Intent("com.apklimit.WEEKLY_RESET_COMPLETED");
        reset.setPackage(getPackageName());
        sendBroadcast(reset);
    }

    /** Confirm the selected app left foreground and returned after its 5-hour cycle ended. */
    private boolean hasLeaveAndReopenEvent(String packageName, long completedAtWallMs) {
        if (completedAtWallMs <= 0L || usageStatsManager == null) return false;
        long now = System.currentTimeMillis();
        UsageEvents events;
        try {
            events = usageStatsManager.queryEvents(completedAtWallMs, now);
        } catch (Exception e) {
            return false;
        }
        if (events == null) return false;
        boolean leftApp = false;
        UsageEvents.Event event = new UsageEvents.Event();
        while (events.hasNextEvent()) {
            events.getNextEvent(event);
            String pkg = event.getPackageName();
            if (pkg == null) continue;
            int type = event.getEventType();
            if (!pkg.equals(packageName) && isForegroundEvent(type)) {
                leftApp = true;
            } else if (pkg.equals(packageName) && isForegroundEvent(type) && leftApp) {
                return true;
            }
        }
        return false;
    }

    private void switchForeground(String packageName) {
        if (packageName == null || packageName.equals(activePackage)) return;
        long nowWall = System.currentTimeMillis();
        long nowElapsed = SystemClock.elapsedRealtime();

        if (activePackage != null && AppLimitStore.getSelectedPackages(this).contains(activePackage)) {
            AppUsageState previous = AppLimitStore.getState(this, activePackage);
            previous.lastUseEndWallMs = nowWall;
            if (previous.waitingForReopen) previous.leftAfterCycle = true;
            AppLimitStore.saveState(this, activePackage, previous);
        }

        activePackage = null;
        lastTickElapsed = nowElapsed;
        Set<String> selected = AppLimitStore.getSelectedPackages(this);
        if (lockOverlayAdded && !packageName.equals(blockedPackage) && !selected.contains(packageName)) {
            hideLockOverlay();
        }
        if (!selected.contains(packageName) || packageName.equals(getPackageName())) {
            hideIsland();
            return;
        }

        if (AppLimitStore.isWeeklyLocked(this)) {
            showLock(packageName);
            return;
        }
        if (lockOverlayAdded) hideLockOverlay();

        AppUsageState state = AppLimitStore.getState(this, packageName);
        if (state.waitingForReopen) {
            boolean reopened = state.leftAfterCycle
                || hasLeaveAndReopenEvent(packageName, state.cycleCompletedWallMs);
            if (reopened) {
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
        activePackage = packageName;
        lastTickElapsed = nowElapsed;
        lastPersistElapsed = nowElapsed;
        updateIsland(state);
    }

    private void tickUsage() {
        if (activePackage == null) return;
        if (AppLimitStore.isWeeklyLocked(this)) {
            String blocked = activePackage;
            AppUsageState lockedState = AppLimitStore.getState(this, blocked);
            lockedState.lastUseEndWallMs = System.currentTimeMillis();
            AppLimitStore.saveState(this, blocked, lockedState);
            activePackage = null;
            showLock(blocked);
            return;
        }

        long now = SystemClock.elapsedRealtime();
        if (lastTickElapsed == 0L) {
            lastTickElapsed = now;
            return;
        }
        long elapsed = Math.max(0L, now - lastTickElapsed);
        lastTickElapsed = now;
        if (elapsed <= 0L) return;

        AppUsageState state = AppLimitStore.getState(this, activePackage);
        if (state.waitingForReopen) {
            updateIsland(state);
            return;
        }

        long remainingInCycle = Math.max(0L, AppLimitStore.CYCLE_LIMIT_MS - state.cycleActualMs);
        long countedActual = Math.min(elapsed, remainingInCycle);
        if (countedActual <= 0L) {
            state.cycleActualMs = 0L;
            state.streakMs = 0L;
            state.waitingForReopen = true;
            AppLimitStore.saveState(this, activePackage, state);
            updateIsland(state);
            return;
        }

        long weighted = ProgressiveCalculator.weightedDurationMs(state.streakMs, countedActual);
        state.cycleActualMs += countedActual;
        state.streakMs += countedActual;
        state.lastUseEndWallMs = System.currentTimeMillis();
        AppLimitStore.addWeeklyUsage(this, activePackage, weighted, state);

        if (state.cycleActualMs >= AppLimitStore.CYCLE_LIMIT_MS) {
            state.cycleActualMs = 0L;
            state.streakMs = 0L;
            state.waitingForReopen = true;
            state.leftAfterCycle = false;
            state.cycleCompletedWallMs = System.currentTimeMillis();
            AppLimitStore.saveState(this, activePackage, state);
        }

        if (AppLimitStore.isWeeklyLocked(this)) {
            String blocked = activePackage;
            AppUsageState lockedState = AppLimitStore.getState(this, blocked);
            lockedState.lastUseEndWallMs = System.currentTimeMillis();
            AppLimitStore.saveState(this, blocked, lockedState);
            activePackage = null;
            showIslandText("APK LIMIT  •  TERKUNCI MINGGUAN");
            showLock(blocked);
            return;
        }

        if (now - lastPersistElapsed >= 5000L) {
            AppLimitStore.saveState(this, activePackage, state);
            lastPersistElapsed = now;
        }
        updateIsland(state);
    }

    private void pauseActivePackage() {
        if (activePackage != null) {
            AppUsageState state = AppLimitStore.getState(this, activePackage);
            state.lastUseEndWallMs = System.currentTimeMillis();
            if (state.waitingForReopen) state.leftAfterCycle = true;
            AppLimitStore.saveState(this, activePackage, state);
            activePackage = null;
            lastTickElapsed = 0L;
            hideIsland();
        }
    }

    private void showLock(String packageName) {
        activePackage = null;
        blockedPackage = packageName;
        hideIsland();
        if (lockOverlay == null) createLockOverlay();
        String label = appLabel(packageName);
        lockAppText.setText(label + " dikunci");
        lockUsageText.setText("Weekly usage: "
            + AppLimitStore.formatDuration(AppLimitStore.getWeeklyUsedMs(this))
            + " / " + AppLimitStore.formatDuration(AppLimitStore.getWeeklyLimitMs(this)));
        lockResetText.setText("Next reset: " + AppLimitStore.formatResetDate(this));
        if (!lockOverlayAdded && windowManager != null) {
            try {
                windowManager.addView(lockOverlay, lockOverlayParams());
                lockOverlayAdded = true;
            } catch (Exception ignored) { }
        }
    }

    private void createLockOverlay() {
        lockOverlay = new LinearLayout(this);
        lockOverlay.setOrientation(LinearLayout.VERTICAL);
        lockOverlay.setGravity(Gravity.CENTER);
        lockOverlay.setPadding(dp(28), dp(28), dp(28), dp(28));
        lockOverlay.setBackgroundColor(0xFF090D18);
        lockOverlay.setClickable(true);
        lockOverlay.setOnClickListener(v -> { });

        TextView emblem = new TextView(this);
        emblem.setText("▣");
        emblem.setTextColor(0xFFC4B5FD);
        emblem.setTextSize(48);
        emblem.setGravity(Gravity.CENTER);
        lockOverlay.addView(emblem, new LinearLayout.LayoutParams(-1, dp(68)));

        TextView title = new TextView(this);
        title.setText("BATAS MINGGUAN TERCAPAI");
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(21);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(-1, -2);
        titleLp.topMargin = dp(12);
        lockOverlay.addView(title, titleLp);

        lockAppText = new TextView(this);
        lockAppText.setTextColor(0xFFC4B5FD);
        lockAppText.setTextSize(16);
        lockAppText.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams appLp = new LinearLayout.LayoutParams(-1, -2);
        appLp.topMargin = dp(8);
        lockOverlay.addView(lockAppText, appLp);

        TextView explanation = new TextView(this);
        explanation.setText("Semua aplikasi yang kamu pilih dikunci karena jatah penggunaan mingguan sudah habis.");
        explanation.setTextColor(0xFFB4B9CA);
        explanation.setTextSize(14);
        explanation.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams explanationLp = new LinearLayout.LayoutParams(-1, -2);
        explanationLp.topMargin = dp(20);
        lockOverlay.addView(explanation, explanationLp);

        LinearLayout details = new LinearLayout(this);
        details.setOrientation(LinearLayout.VERTICAL);
        details.setPadding(dp(18), dp(18), dp(18), dp(18));
        GradientDrawable detailsBg = new GradientDrawable();
        detailsBg.setColor(0xFF171B2D);
        detailsBg.setCornerRadius(dp(20));
        detailsBg.setStroke(dp(1), 0xFF343950);
        details.setBackground(detailsBg);
        LinearLayout.LayoutParams detailsLp = new LinearLayout.LayoutParams(-1, -2);
        detailsLp.topMargin = dp(26);
        lockOverlay.addView(details, detailsLp);

        lockUsageText = new TextView(this);
        lockUsageText.setTextColor(0xFFFFFFFF);
        lockUsageText.setTextSize(14);
        details.addView(lockUsageText);
        lockResetText = new TextView(this);
        lockResetText.setTextColor(0xFFB4B9CA);
        lockResetText.setTextSize(13);
        LinearLayout.LayoutParams resetLp = new LinearLayout.LayoutParams(-1, -2);
        resetLp.topMargin = dp(12);
        details.addView(lockResetText, resetLp);

        Button home = new Button(this);
        home.setText("Kembali ke layar utama");
        home.setAllCaps(false);
        home.setTextColor(0xFFFFFFFF);
        home.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF7C5CDC));
        LinearLayout.LayoutParams homeLp = new LinearLayout.LayoutParams(-1, dp(52));
        homeLp.topMargin = dp(26);
        lockOverlay.addView(home, homeLp);
        home.setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_MAIN);
            intent.addCategory(Intent.CATEGORY_HOME);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try { startActivity(intent); } catch (Exception ignored) { }
        });

        TextView footer = new TextView(this);
        footer.setText("APK Limit • pemantauan lokal");
        footer.setTextColor(0xFF777F98);
        footer.setTextSize(11);
        footer.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams footerLp = new LinearLayout.LayoutParams(-1, -2);
        footerLp.topMargin = dp(18);
        lockOverlay.addView(footer, footerLp);
    }

    private WindowManager.LayoutParams lockOverlayParams() {
        return new WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT);
    }

    private void hideLockOverlay() {
        if (lockOverlayAdded && windowManager != null && lockOverlay != null) {
            try { windowManager.removeView(lockOverlay); } catch (Exception ignored) { }
        }
        lockOverlayAdded = false;
        blockedPackage = null;
    }

    private void updateIsland(AppUsageState state) {
        if (activePackage == null || state == null) return;
        if (state.waitingForReopen) {
            showIslandText(appLabel(activePackage) + "  •  SIKLUS SELESAI  •  BUKA ULANG");
            return;
        }
        String label = appLabel(activePackage);
        long remaining = Math.max(0L, AppLimitStore.CYCLE_LIMIT_MS - state.cycleActualMs);
        double multiplier = ProgressiveCalculator.multiplierAt(state.streakMs);
        long weeklyRemaining = Math.max(0L, AppLimitStore.getWeeklyLimitMs(this) - AppLimitStore.getWeeklyUsedMs(this));
        String text = label + "  •  " + AppLimitStore.formatShortDuration(remaining)
            + "  •  " + String.format(java.util.Locale.US, "%.1fx", multiplier)
            + "  •  " + AppLimitStore.formatDuration(weeklyRemaining) + " left";
        showIslandText(text);
    }

    private String appLabel(String packageName) {
        try {
            return getPackageManager().getApplicationLabel(
                getPackageManager().getApplicationInfo(packageName, 0)).toString();
        } catch (Exception e) {
            return packageName;
        }
    }

    private void showIslandText(String text) {
        if (windowManager == null) return;
        if (islandView == null) createIsland();
        islandText.setText(text);
        if (!islandAdded) {
            try {
                windowManager.addView(islandView, islandParams());
                islandAdded = true;
            } catch (Exception ignored) { }
        }
    }

    private void createIsland() {
        islandView = new LinearLayout(this);
        islandView.setOrientation(LinearLayout.HORIZONTAL);
        islandView.setGravity(Gravity.CENTER);
        islandView.setPadding(dp(16), dp(9), dp(16), dp(9));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xF0181722);
        bg.setCornerRadius(dp(30));
        bg.setStroke(dp(1), 0xFF6D5AA8);
        islandView.setBackground(bg);
        islandText = new TextView(this);
        islandText.setTextColor(0xFFFFFFFF);
        islandText.setTextSize(11.5f);
        islandText.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        islandText.setSingleLine(true);
        islandText.setMaxEms(27);
        islandView.addView(islandText, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
    }

    private WindowManager.LayoutParams islandParams() {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        p.y = dp(8);
        return p;
    }

    private void hideIsland() {
        if (islandAdded && windowManager != null && islandView != null) {
            try { windowManager.removeView(islandView); } catch (Exception ignored) { }
        }
        islandAdded = false;
    }

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public void onDestroy() {
        running = false;
        handler.removeCallbacks(ticker);
        if (screenReceiver != null) {
            try { unregisterReceiver(screenReceiver); } catch (Exception ignored) { }
            screenReceiver = null;
        }
        if (activePackage != null) {
            AppUsageState state = AppLimitStore.getState(this, activePackage);
            state.lastUseEndWallMs = System.currentTimeMillis();
            if (state.waitingForReopen) state.leftAfterCycle = true;
            AppLimitStore.saveState(this, activePackage, state);
        }
        hideIsland();
        hideLockOverlay();
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
}
