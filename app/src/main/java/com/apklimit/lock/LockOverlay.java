package com.apklimit.lock;

import android.content.Context;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.apklimit.core.AppLimitStore;
import com.apklimit.core.LockPolicy;
import com.apklimit.island.IslandController;

import java.text.DateFormat;
import java.util.Date;

/** Full-screen lock drawn over a blocked app, with a live countdown and the emergency pass. */
public final class LockOverlay {
    public interface Listener {
        void onGoHome();
        void onEmergencyGranted(String packageName);
    }

    private final Context context;
    private final WindowManager windowManager;
    private final Listener listener;
    private boolean attached;
    private String packageName;

    private ScrollView root;
    private LinearLayout info;
    private PinPad pinPad;
    private ImageView icon;
    private TextView title;
    private TextView appName;
    private TextView countdown;
    private TextView untilText;
    private TextView explanation;
    private Button emergency;

    public LockOverlay(Context context, Listener listener) {
        this.context = context;
        this.listener = listener;
        this.windowManager = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
    }

    public boolean isShowing() { return attached; }

    public String lockedPackage() { return packageName; }

    public void show(String pkg, String label, Drawable appIcon, LockPolicy.Decision decision) {
        if (root == null) build();
        if (!attached || !pkg.equals(packageName)) {
            packageName = pkg;
            icon.setImageDrawable(appIcon);
            appName.setText(label);
            showPin(false);
        }
        update(decision);
        if (attached) return;
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.OPAQUE);
        p.setTitle("APK Limit Lock");
        IslandController.useWholeScreen(p);
        try {
            windowManager.addView(root, p);
            attached = true;
        } catch (RuntimeException e) {
            // The overlay permission can be revoked at any moment; the service stops itself.
            attached = false;
        }
    }

    /** Refreshes the countdown; called once per second while the lock is visible. */
    public void update(LockPolicy.Decision decision) {
        long now = System.currentTimeMillis();
        switch (decision.reason) {
            case DAILY:
                title.setText("Batas harian tercapai");
                explanation.setText("Jatah hari ini untuk aplikasi ini sudah habis. "
                    + "Jatah baru mulai tengah malam.");
                break;
            case SCHEDULE:
                title.setText("Jam blokir sedang berjalan");
                explanation.setText("Semua aplikasi terpilih ditutup sampai jadwal selesai.");
                break;
            default:
                title.setText("Batas mingguan tercapai");
                explanation.setText("Jatah bersama untuk semua aplikasi terpilih sudah habis: "
                    + AppLimitStore.formatDuration(AppLimitStore.getWeeklyUsedMs(context)) + " dari "
                    + AppLimitStore.formatDuration(AppLimitStore.getWeeklyLimitMs(context)) + ".");
        }
        countdown.setText(formatLong(decision.untilMs - now));
        untilText.setText("Terbuka lagi " + DateFormat.getDateTimeInstance(
            DateFormat.MEDIUM, DateFormat.SHORT).format(new Date(decision.untilMs)));
        int left = AppLimitStore.getEmergencyRemaining(context);
        emergency.setEnabled(left > 0);
        emergency.setAlpha(left > 0 ? 1f : 0.5f);
        emergency.setText(left > 0 ? "Buka darurat 5 menit (sisa " + left + "x hari ini)"
            : "Jatah darurat hari ini habis");
    }

    private static String formatLong(long millis) {
        long days = Math.max(0L, millis) / 86_400_000L;
        String clock = AppLimitStore.formatCountdown(Math.max(0L, millis) % 86_400_000L);
        return days > 0L ? days + " hari " + clock : clock;
    }

    public void hide() {
        if (attached) {
            try { windowManager.removeViewImmediate(root); }
            catch (IllegalArgumentException ignored) { }
        }
        attached = false;
        packageName = null;
    }

    private void onEmergency() {
        if (!AppLimitStore.hasPin(context)) {
            grant();
            return;
        }
        showPin(true);
        pinPad.ask("Masukkan PIN untuk buka darurat", pin -> {
            if (AppLimitStore.verifyPin(context, pin)) {
                grant();
                return null;
            }
            return pinError(context);
        });
    }

    /** Message for a rejected PIN, including the pause after repeated mistakes. */
    public static String pinError(Context context) {
        long blocked = AppLimitStore.getPinBlockMs(context);
        return blocked > 0L ? "Terlalu banyak salah. Coba lagi dalam "
            + (blocked / 1000L + 1L) + " detik." : "PIN salah.";
    }

    private void grant() {
        String pkg = packageName;
        if (pkg != null && AppLimitStore.useEmergencyPass(context, pkg)) {
            listener.onEmergencyGranted(pkg);
        }
    }

    private void showPin(boolean visible) {
        info.setVisibility(visible ? View.GONE : View.VISIBLE);
        pinPad.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    private void build() {
        root = new ScrollView(context);
        root.setFillViewport(true);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{0xFF090D18, 0xFF17152F, 0xFF0B1020}));
        LinearLayout page = new LinearLayout(context);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setGravity(Gravity.CENTER);
        page.setPadding(dp(28), dp(56), dp(28), dp(56));
        root.addView(page, new ScrollView.LayoutParams(-1, -2));

        icon = new ImageView(context);
        page.addView(icon, new LinearLayout.LayoutParams(dp(68), dp(68)));
        appName = label(16, 0xFFC4B5FD, true);
        add(page, appName, 12);

        info = new LinearLayout(context);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setGravity(Gravity.CENTER_HORIZONTAL);
        page.addView(info, new LinearLayout.LayoutParams(-1, -2));
        title = label(22, 0xFFFFFFFF, true);
        add(info, title, 22);
        countdown = label(38, 0xFFFFFFFF, true);
        countdown.setFontFeatureSettings("tnum");
        add(info, countdown, 14);
        untilText = label(13, 0xFFB4B9CA, false);
        add(info, untilText, 4);
        explanation = label(14, 0xFFB4B9CA, false);
        add(info, explanation, 22);

        pinPad = new PinPad(context);
        add(page, pinPad, 22);

        Button home = button("Kembali ke layar utama", 0xFF7C5CDC);
        LinearLayout.LayoutParams homeLp = new LinearLayout.LayoutParams(-1, dp(52));
        homeLp.topMargin = dp(30);
        page.addView(home, homeLp);
        home.setOnClickListener(v -> {
            showPin(false);
            listener.onGoHome();
        });
        emergency = button("", 0xFF24213D);
        LinearLayout.LayoutParams emergencyLp = new LinearLayout.LayoutParams(-1, dp(52));
        emergencyLp.topMargin = dp(28);
        info.addView(emergency, emergencyLp);
        emergency.setOnClickListener(v -> onEmergency());
    }

    private Button button(String text, int color) {
        Button b = new Button(context);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(0xFFFFFFFF);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(color));
        return b;
    }

    private void add(LinearLayout parent, View child, int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(topDp);
        parent.addView(child, lp);
    }

    private TextView label(float size, int color, boolean bold) {
        TextView t = new TextView(context);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }

    private int dp(float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
