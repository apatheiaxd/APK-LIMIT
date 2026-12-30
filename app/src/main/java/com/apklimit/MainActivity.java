package com.apklimit;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.AppOpsManager;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Build;
import android.os.Process;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import com.apklimit.core.AppLimitStore;
import com.apklimit.core.AppUsageState;
import com.apklimit.core.BlockSchedule;
import com.apklimit.core.LocalDay;
import com.apklimit.core.ProgressiveCalculator;
import com.apklimit.island.IslandContent;
import com.apklimit.island.IslandController;
import com.apklimit.lock.LockOverlay;
import com.apklimit.lock.PinPad;
import com.apklimit.service.AppMonitorService;
import com.apklimit.service.WeeklyResetReceiver;
import com.apklimit.ui.TourGuide;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class MainActivity extends Activity {
    private static final int BG = Color.rgb(11, 16, 32);
    private static final int CARD = Color.rgb(23, 28, 47);
    private static final int MUTED = Color.rgb(163, 171, 194);
    private static final int PURPLE = Color.rgb(167, 139, 250);
    private static final int WHITE = Color.WHITE;

    private LinearLayout content;
    private ScrollView mainScroll;
    private LinearLayout weeklyCardView;
    private LinearLayout analyticsCardView;
    private LinearLayout historyCardView;
    private LinearLayout monitorCardView;
    private LinearLayout settingsCardView;
    private LinearLayout appPickerCardView;
    private LinearLayout usageCardView;
    private EditText weeklyHours;
    private Spinner resetDay;
    private Button resetTimeButton;
    private int resetHour;
    private int resetMinute;
    private Set<String> selected;
    private LinearLayout scheduleCardView;
    private LinearLayout pinCardView;
    private LinearLayout islandCardView;
    /** Launchable apps for the current render; loading them is slow. */
    private List<ResolveInfo> launchableApps;
    /** The PIN was entered since this screen was opened. */
    private boolean pinUnlocked;
    private IslandController islandPreview;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        selected = AppLimitStore.getSelectedPackages(this);
        resetHour = AppLimitStore.getResetHour(this);
        resetMinute = AppLimitStore.getResetMinute(this);
        WeeklyResetReceiver.scheduleNext(this);
        render();
        if (TourGuide.shouldShow(this)) {
            getWindow().getDecorView().post(() -> TourGuide.show(this));
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (content != null) render();
    }

    @Override
    protected void onStop() {
        super.onStop();
        pinUnlocked = false;
        if (islandPreview != null) islandPreview.hide();
    }

    /** Runs a change that could loosen the lock, after asking for the PIN when one is set. */
    private void withPin(Runnable action) {
        if (pinUnlocked || !AppLimitStore.hasPin(this)) {
            action.run();
            return;
        }
        showPinDialog("Masukkan PIN", (dialog, pad) -> pin -> {
            if (!AppLimitStore.verifyPin(this, pin)) return LockOverlay.pinError(this);
            pinUnlocked = true;
            dialog.dismiss();
            action.run();
            return null;
        });
    }

    private interface PinFlow {
        PinPad.OnSubmit start(AlertDialog dialog, PinPad pad);
    }

    private void showPinDialog(String prompt, PinFlow flow) {
        PinPad pad = new PinPad(this);
        pad.setPadding(dp(16), dp(24), dp(16), dp(16));
        pad.setBackground(roundBg(0xFF171329, 0x665E5A91, 22));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(pad);
        AlertDialog dialog = new AlertDialog.Builder(this).setView(scroll).create();
        pad.ask(prompt, flow.start(dialog, pad));
        dialog.show();
        dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
    }

    private void createPin() {
        showPinDialog("Buat PIN baru (4 sampai 8 angka)", (dialog, pad) -> first -> {
            pad.ask("Ulangi PIN", second -> {
                if (!first.equals(second)) return "PIN tidak sama. Coba lagi.";
                AppLimitStore.setPin(this, first);
                dialog.dismiss();
                toast("PIN aktif.");
                render();
                return null;
            });
            return null;
        });
    }

    private void render() {
        final int scrollY = mainScroll == null ? 0 : mainScroll.getScrollY();
        launchableApps = null;
        selected = AppLimitStore.getSelectedPackages(this);
        ScrollView scroll = new ScrollView(this);
        mainScroll = scroll;
        scroll.setFillViewport(true);
        GradientDrawable aurora = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{0xFF090F22, 0xFF17152F, 0xFF101C32, 0xFF0B1020});
        scroll.setBackground(aurora);
        if (Build.VERSION.SDK_INT >= 30) {
            scroll.setOnApplyWindowInsetsListener((v, insets) -> {
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                v.setPadding(dp(20), dp(22) + bars.top, dp(20), dp(34) + bars.bottom);
                return insets;
            });
        } else {
            scroll.setFitsSystemWindows(true);
        }
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        if (Build.VERSION.SDK_INT < 30) content.setPadding(dp(20), dp(22), dp(20), dp(34));
        scroll.addView(content, new ScrollView.LayoutParams(
            ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);

        TextView eyebrow = text("PERSONAL DIGITAL DISCIPLINE", 10, PURPLE, true);
        eyebrow.setLetterSpacing(0.14f);
        content.addView(eyebrow);
        TextView title = text("APK Limit", 32, WHITE, true);
        title.setShadowLayer(dp(18), 0f, 0f, 0x887C5CDC);
        LinearLayout.LayoutParams titleLp = wrap();
        titleLp.topMargin = dp(4);
        content.addView(title, titleLp);
        TextView subtitle = text("Kendalikan penggunaan aplikasi dengan kuota progresif.", 13, MUTED, false);
        LinearLayout.LayoutParams subLp = wrap();
        subLp.topMargin = dp(5);
        content.addView(subtitle, subLp);
        addQuickNavigation();

        addWeeklyCard();
        addAnalyticsCard();
        addHistoryCard();
        addMonitorCard();
        addWeeklySettings();
        addAppPicker();
        addSelectedUsage();
        addScheduleCard();
        addIslandCard();
        addPinCard();

        TextView footer = text("v" + versionName() + " • Data hanya di HP ini • Lisensi", 11, MUTED, false);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(0, dp(12), 0, dp(12));
        footer.setOnClickListener(v -> showLicenses());
        LinearLayout.LayoutParams footerLp = wrap();
        footerLp.topMargin = dp(24);
        content.addView(footer, footerLp);
        if (scrollY > 0) scroll.post(() -> scroll.scrollTo(0, scrollY));
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "?";
        }
    }

    private void showLicenses() {
        String notices;
        try (java.io.InputStream in = getAssets().open("THIRD_PARTY_NOTICES.md");
                java.util.Scanner scanner = new java.util.Scanner(in, "UTF-8").useDelimiter("\\A")) {
            notices = scanner.hasNext() ? scanner.next() : "";
        } catch (java.io.IOException e) {
            notices = "Berkas lisensi tidak ditemukan.";
        }
        new AlertDialog.Builder(this).setTitle("Lisensi").setMessage(notices)
            .setPositiveButton("Tutup", null).show();
    }

    private void addQuickNavigation() {
        LinearLayout rail = horizontal();
        rail.setGravity(Gravity.CENTER_VERTICAL);
        String[] labels = {"Ringkasan", "Analitik", "Riwayat", "Monitoring", "Pengaturan", "Aplikasi", "Batas harian", "Jam blokir", "Island", "PIN", "Panduan"};
        int[] targets = {0, 1, 2, 3, 4, 5, 6, 8, 9, 10, 7};
        for (int i = 0; i < labels.length; i++) {
            final int target = targets[i];
            TextView chip = text(labels[i], 11, WHITE, true);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(12), dp(9), dp(12), dp(9));
            chip.setBackground(roundBg(0xFF24213D, 0x665F55A0, 18));
            chip.setClickable(true);
            chip.setFocusable(true);
            chip.setOnClickListener(v -> {
                if (target == 7) TourGuide.show(this);
                else scrollToSection(target);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = dp(7);
            rail.addView(chip, lp);
        }
        HorizontalScrollView navScroll = new HorizontalScrollView(this);
        navScroll.setHorizontalScrollBarEnabled(false);
        navScroll.addView(rail, new HorizontalScrollView.LayoutParams(-2, -2));
        LinearLayout.LayoutParams railLp = wrap();
        railLp.topMargin = dp(18);
        content.addView(navScroll, railLp);
    }

    private void scrollToSection(int target) {
        View destination;
        switch (target) {
            case 1: destination = analyticsCardView; break;
            case 2: destination = historyCardView; break;
            case 3: destination = monitorCardView; break;
            case 4: destination = settingsCardView; break;
            case 5: destination = appPickerCardView; break;
            case 6: destination = usageCardView; break;
            case 8: destination = scheduleCardView; break;
            case 9: destination = islandCardView; break;
            case 10: destination = pinCardView; break;
            default: destination = weeklyCardView;
        }
        if (destination != null && mainScroll != null) {
            mainScroll.post(() -> mainScroll.smoothScrollTo(0,
                Math.max(0, destination.getTop() - dp(12))));
        }
    }

    private void addWeeklyCard() {
        long used = AppLimitStore.getWeeklyUsedMs(this);
        long limit = Math.max(1L, AppLimitStore.getWeeklyLimitMs(this));
        long remaining = Math.max(0L, limit - used);
        boolean locked = AppLimitStore.isWeeklyLocked(this);
        LinearLayout card = card();
        addSectionLabel(card, "WEEKLY ALLOWANCE");
        LinearLayout row = horizontal();
        TextView value = text(AppLimitStore.formatDuration(used), 25, WHITE, true);
        row.addView(value, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView total = text("/ " + AppLimitStore.formatDuration(limit), 14, MUTED, false);
        total.setGravity(Gravity.BOTTOM | Gravity.END);
        row.addView(total);
        card.addView(row);

        ProgressBar progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(1000);
        progress.setProgress((int) Math.min(1000L, used * 1000L / limit));
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(locked ? 0xFFF87171 : PURPLE));
        progress.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF343950));
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(-1, dp(8));
        pp.topMargin = dp(14);
        card.addView(progress, pp);

        LinearLayout info = horizontal();
        TextView left = text("Sisa " + AppLimitStore.formatDuration(remaining), 12, MUTED, false);
        info.addView(left, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView status = text(locked ? "ALL APPS LOCKED" : "ACTIVE", 10,
            locked ? 0xFFFCA5A5 : 0xFF86EFAC, true);
        info.addView(status);
        LinearLayout.LayoutParams infoLp = wrap();
        infoLp.topMargin = dp(12);
        card.addView(info, infoLp);

        TextView reset = text("Reset: " + AppLimitStore.formatResetDate(this), 11, MUTED, false);
        LinearLayout.LayoutParams resetLp = wrap();
        resetLp.topMargin = dp(8);
        card.addView(reset, resetLp);
        weeklyCardView = card;
        addCardToContent(card);
    }

    private void addAnalyticsCard() {
        LinearLayout card = card();
        addSectionLabel(card, "WEEKLY CONTRIBUTION ANALYTICS");
        long weeklyUsed = AppLimitStore.getWeeklyUsedMs(this);
        long weeklyLimit = Math.max(1L, AppLimitStore.getWeeklyLimitMs(this));
        TextView total = text("Total kontribusi tertimbang: "
            + AppLimitStore.formatDuration(weeklyUsed), 16, WHITE, true);
        card.addView(total);
        TextView explanation = text("Kontribusi menggabungkan penggunaan semua aplikasi terpilih setelah multiplier progresif.",
            11, MUTED, false);
        LinearLayout.LayoutParams ep = wrap(); ep.topMargin = dp(5); card.addView(explanation, ep);

        List<ResolveInfo> apps = getLaunchableApps();
        boolean hasContribution = false;
        for (ResolveInfo info : apps) {
            String pkg = info.activityInfo.packageName;
            if (!selected.contains(pkg)) continue;
            AppUsageState state = AppLimitStore.getState(this, pkg);
            if (state.weeklyContributionMs <= 0L) continue;
            hasContribution = true;
            LinearLayout row = horizontal();
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView app = text(info.loadLabel(getPackageManager()).toString(), 12, WHITE, true);
            row.addView(app, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView amount = text(AppLimitStore.formatDuration(state.weeklyContributionMs), 11, MUTED, false);
            row.addView(amount);
            LinearLayout.LayoutParams rowLp = wrap(); rowLp.topMargin = dp(13); card.addView(row, rowLp);
            ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            bar.setMax(1000);
            bar.setProgress((int)Math.min(1000L, state.weeklyContributionMs * 1000L / weeklyLimit));
            bar.setProgressTintList(android.content.res.ColorStateList.valueOf(PURPLE));
            bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF343950));
            LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(-1, dp(6));
            barLp.topMargin = dp(5); card.addView(bar, barLp);
        }
        if (!hasContribution) {
            TextView empty = text("Belum ada kontribusi minggu ini. Grafik akan terisi ketika aplikasi terpilih digunakan.",
                12, MUTED, false);
            LinearLayout.LayoutParams emptyLp = wrap(); emptyLp.topMargin = dp(14); card.addView(empty, emptyLp);
        }
        analyticsCardView = card;
        addCardToContent(card);
    }

    private void addHistoryCard() {
        LinearLayout card = card();
        addSectionLabel(card, "RECENT USAGE SESSIONS");
        org.json.JSONArray sessions = AppLimitStore.getRecentSessions(this, 12);
        if (sessions.length() == 0) {
            TextView empty = text("Riwayat sesi akan muncul setelah aplikasi terpilih selesai digunakan.", 12, MUTED, false);
            card.addView(empty);
        } else {
            java.text.DateFormat dateFormat = new java.text.SimpleDateFormat(
                "dd MMM, HH:mm", Locale.getDefault());
            for (int i = 0; i < sessions.length(); i++) {
                org.json.JSONObject session = sessions.optJSONObject(i);
                if (session == null) continue;
                String pkg = session.optString("packageName", "");
                String label;
                try {
                    label = getPackageManager().getApplicationLabel(
                        getPackageManager().getApplicationInfo(pkg, 0)).toString();
                } catch (Exception e) {
                    label = pkg;
                }
                long start = session.optLong("startWallMs", 0L);
                long actual = session.optLong("actualMs", 0L);
                long weighted = session.optLong("weightedMs", 0L);
                LinearLayout row = horizontal();
                row.setGravity(Gravity.CENTER_VERTICAL);
                LinearLayout info = new LinearLayout(this);
                info.setOrientation(LinearLayout.VERTICAL);
                info.addView(text(label, 13, WHITE, true));
                info.addView(text(start > 0L ? dateFormat.format(new java.util.Date(start)) : "Waktu tidak tersedia",
                    10, MUTED, false));
                row.addView(info, new LinearLayout.LayoutParams(0, -2, 1f));
                LinearLayout values = new LinearLayout(this);
                values.setOrientation(LinearLayout.VERTICAL);
                values.setGravity(Gravity.END);
                values.addView(text(AppLimitStore.formatDuration(actual), 11, WHITE, true));
                values.addView(text("Bobot " + AppLimitStore.formatDuration(weighted), 10, MUTED, false));
                row.addView(values);
                LinearLayout.LayoutParams rowLp = wrap();
                rowLp.topMargin = dp(12);
                card.addView(row, rowLp);
                if (i < sessions.length() - 1) {
                    View divider = new View(this);
                    divider.setBackgroundColor(0xFF30374D);
                    LinearLayout.LayoutParams dividerLp = new LinearLayout.LayoutParams(-1, dp(1));
                    dividerLp.topMargin = dp(9);
                    card.addView(divider, dividerLp);
                }
            }
        }
        historyCardView = card;
        addCardToContent(card);
    }

    private void addMonitorCard() {
        boolean usageGranted = hasUsageAccess();
        boolean overlayGranted = Settings.canDrawOverlays(this);
        boolean running = AppMonitorService.isRunning();
        LinearLayout card = card();
        addSectionLabel(card, "MONITOR SERVICE");
        TextView state = text(running ? "Monitoring aktif" : "Monitoring tidak aktif", 17,
            running ? 0xFF86EFAC : 0xFFFCD34D, true);
        card.addView(state);
        TextView detail = text("APK Limit membaca metadata event penggunaan aplikasi melalui Usage Access. Tidak membaca isi layar, tidak mengambil screenshot, dan tidak mengirim data ke internet.", 12, MUTED, false);
        LinearLayout.LayoutParams detailLp = wrap();
        detailLp.topMargin = dp(6);
        card.addView(detail, detailLp);

        addPermissionRow(card, "Usage Access", usageGranted ? "Diizinkan" : "Belum diizinkan", usageGranted);
        addPermissionRow(card, "Display over other apps", overlayGranted ? "Diizinkan" : "Belum diizinkan", overlayGranted);

        Button usage = button(usageGranted ? "Buka pengaturan Usage Access" : "Izinkan Usage Access");
        LinearLayout.LayoutParams usageLp = new LinearLayout.LayoutParams(-1, dp(46));
        usageLp.topMargin = dp(12);
        card.addView(usage, usageLp);
        usage.setOnClickListener(v -> {
            try { startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)); }
            catch (Exception e) { toast("Pengaturan Usage Access tidak tersedia."); }
        });

        Button overlay = button(overlayGranted ? "Buka pengaturan overlay" : "Izinkan Display over other apps");
        LinearLayout.LayoutParams overlayLp = new LinearLayout.LayoutParams(-1, dp(46));
        overlayLp.topMargin = dp(8);
        card.addView(overlay, overlayLp);
        overlay.setOnClickListener(v -> {
            try {
                Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    android.net.Uri.parse("package:" + getPackageName()));
                startActivity(i);
            } catch (Exception e) { toast("Pengaturan overlay tidak tersedia."); }
        });

        Button monitor = button(running ? "Hentikan monitoring" : "Mulai monitoring");
        LinearLayout.LayoutParams monitorLp = new LinearLayout.LayoutParams(-1, dp(48));
        monitorLp.topMargin = dp(12);
        card.addView(monitor, monitorLp);
        monitor.setEnabled(running || (usageGranted && overlayGranted));
        monitor.setAlpha(monitor.isEnabled() ? 1f : 0.48f);
        monitor.setOnClickListener(v -> {
            if (AppMonitorService.isRunning()) {
                withPin(() -> {
                    AppLimitStore.setMonitorEnabled(this, false);
                    stopService(new Intent(this, AppMonitorService.class));
                    content.postDelayed(this::render, 300);
                });
            } else {
                startMonitorWithNotificationPermission();
            }
        });
        monitorCardView = card;
        addCardToContent(card);
    }

    private void addPermissionRow(LinearLayout parent, String label, String state, boolean granted) {
        LinearLayout row = horizontal();
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView left = text(label, 12, MUTED, false);
        row.addView(left, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView right = text(state, 12, granted ? 0xFF86EFAC : 0xFFFCD34D, true);
        row.addView(right);
        LinearLayout.LayoutParams lp = wrap();
        lp.topMargin = dp(9);
        parent.addView(row, lp);
    }

    private boolean hasUsageAccess() {
        try {
            AppOpsManager appOps = (AppOpsManager) getSystemService(APP_OPS_SERVICE);
            if (appOps == null) return false;
            return appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(), getPackageName()) == AppOpsManager.MODE_ALLOWED;
        } catch (Exception e) {
            return false;
        }
    }

    private static final int REQUEST_POST_NOTIFICATIONS = 5101;

    private void startMonitorWithNotificationPermission() {
        if (!hasUsageAccess() || !Settings.canDrawOverlays(this)) {
            toast("Berikan kedua izin monitoring terlebih dahulu.");
            render();
            return;
        }
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},
                REQUEST_POST_NOTIFICATIONS);
            return;
        }
        startMonitorService();
    }

    private void startMonitorService() {
        Intent service = new Intent(this, AppMonitorService.class);
        try {
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(service);
            else startService(service);
            AppLimitStore.setMonitorEnabled(this, true);
            toast("Monitoring dimulai dan akan aktif lagi setelah HP dinyalakan ulang.");
        } catch (Exception e) {
            toast("Monitoring gagal dimulai. Periksa izin dan pengaturan baterai HyperOS.");
        }
        content.postDelayed(this::render, 500);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_POST_NOTIFICATIONS) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startMonitorService();
            } else {
                toast("Izin notifikasi tidak diberikan. Monitoring tetap dimulai; status layanan dapat dilihat di Active apps.");
                startMonitorService();
            }
        }
    }

    private void addWeeklySettings() {
        LinearLayout card = card();
        addSectionLabel(card, "WEEKLY SETTINGS");
        TextView desc = text("Satu kuota bersama untuk semua aplikasi yang dipilih. Perubahan setelah penggunaan dimulai berlaku pada reset mingguan berikutnya.", 12, MUTED, false);
        card.addView(desc);

        TextView budgetLabel = text("Jatah mingguan (jam)", 12, WHITE, true);
        LinearLayout.LayoutParams bl = wrap(); bl.topMargin = dp(14); card.addView(budgetLabel, bl);
        weeklyHours = new EditText(this);
        weeklyHours.setSingleLine(true);
        weeklyHours.setText(String.format(Locale.US, "%.1f", AppLimitStore.getPendingWeeklyLimitMs(this) / 3600000d));
        weeklyHours.setTextColor(WHITE);
        weeklyHours.setHintTextColor(MUTED);
        weeklyHours.setHint("Contoh: 40");
        weeklyHours.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        weeklyHours.setPadding(dp(14), 0, dp(14), 0);
        weeklyHours.setBackground(roundBg(0xFF10172A, 0xFF404966, 12));
        LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(-1, dp(48));
        inputLp.topMargin = dp(7); card.addView(weeklyHours, inputLp);

        TextView resetLabel = text("Reset mingguan", 12, WHITE, true);
        LinearLayout.LayoutParams rl = wrap(); rl.topMargin = dp(14); card.addView(resetLabel, rl);
        String[] dayNames = {"Minggu", "Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu"};
        resetDay = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, dayNames);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        resetDay.setAdapter(adapter);
        resetDay.setSelection(Math.max(0, Math.min(6, AppLimitStore.getResetDay(this) - Calendar.SUNDAY)));
        LinearLayout.LayoutParams dayLp = new LinearLayout.LayoutParams(-1, dp(48));
        dayLp.topMargin = dp(7); card.addView(resetDay, dayLp);

        resetTimeButton = button(String.format(Locale.getDefault(), "Jam reset: %02d:%02d", resetHour, resetMinute));
        LinearLayout.LayoutParams timeLp = new LinearLayout.LayoutParams(-1, dp(46));
        timeLp.topMargin = dp(8); card.addView(resetTimeButton, timeLp);
        resetTimeButton.setOnClickListener(v -> new TimePickerDialog(this, (view, hour, minute) -> {
            resetHour = hour; resetMinute = minute;
            resetTimeButton.setText(String.format(Locale.getDefault(), "Jam reset: %02d:%02d", hour, minute));
        }, resetHour, resetMinute, true).show());

        Button save = button("Simpan pengaturan");
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(-1, dp(48));
        saveLp.topMargin = dp(12); card.addView(save, saveLp);
        save.setOnClickListener(v -> withPin(this::saveWeeklySettings));
        settingsCardView = card;
        addCardToContent(card);
    }

    private void saveWeeklySettings() {
        try {
            double hours = Double.parseDouble(weeklyHours.getText().toString().trim());
            if (!AppLimitStore.setWeeklyLimitHours(this, hours)) {
                toast("Masukkan jatah antara 1 sampai 168 jam.");
                return;
            }
            int selectedIndex = resetDay.getSelectedItemPosition();
            int day = Calendar.SUNDAY + selectedIndex;
            AppLimitStore.setResetSchedule(this, day, resetHour, resetMinute);
            WeeklyResetReceiver.scheduleNext(this);
            if (AppLimitStore.getWeeklyUsedMs(this) > 0L) {
                toast("Jatah baru disimpan dan berlaku pada reset mingguan berikutnya.");
            } else {
                toast("Pengaturan mingguan disimpan.");
            }
            render();
        } catch (NumberFormatException e) {
            toast("Format jatah mingguan tidak valid.");
        }
    }

    private void addAppPicker() {
        LinearLayout card = card();
        LinearLayout header = horizontal();
        TextView label = text("APLIKASI TERPILIH", 11, PURPLE, true);
        header.addView(label, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView count = text(selected.size() + " dipilih", 11, MUTED, false);
        header.addView(count);
        card.addView(header);
        TextView hint = text("Pilih aplikasi yang masuk ke kuota mingguan bersama.", 12, MUTED, false);
        LinearLayout.LayoutParams hintLp = wrap(); hintLp.topMargin = dp(6); card.addView(hint, hintLp);
        TextView caution = text("Hindari memilih Telepon, Launcher, Pengaturan, aplikasi autentikator, atau aplikasi darurat.", 11, 0xFFFCD34D, false);
        LinearLayout.LayoutParams cautionLp = wrap(); cautionLp.topMargin = dp(8); card.addView(caution, cautionLp);

        List<ResolveInfo> apps = getLaunchableApps();
        if (apps.isEmpty()) {
            TextView empty = text("Tidak ada aplikasi launcher yang ditemukan.", 13, MUTED, false);
            LinearLayout.LayoutParams ep = wrap(); ep.topMargin = dp(16); card.addView(empty, ep);
        }
        for (ResolveInfo info : apps) {
            String pkg = info.activityInfo.packageName;
            LinearLayout row = horizontal();
            row.setGravity(Gravity.CENTER_VERTICAL);
            ImageView icon = new ImageView(this);
            try { icon.setImageDrawable(info.loadIcon(getPackageManager())); } catch (Exception ignored) { }
            LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(36), dp(36));
            iconLp.rightMargin = dp(12);
            row.addView(icon, iconLp);

            CheckBox check = checkBox(info.loadLabel(getPackageManager()).toString(),
                selected.contains(pkg));
            row.addView(check, new LinearLayout.LayoutParams(0, -2, 1f));
            check.setOnCheckedChangeListener((button, isChecked) -> {
                if (isChecked == selected.contains(pkg)) return;
                if (isChecked) {
                    selected.add(pkg);
                } else if (AppLimitStore.hasPin(this) && !pinUnlocked) {
                    // Removing an app loosens the lock: keep it ticked until the PIN is right.
                    button.setChecked(true);
                    withPin(() -> button.setChecked(false));
                    return;
                } else {
                    selected.remove(pkg);
                }
                AppLimitStore.setSelectedPackages(this, selected);
                count.setText(selected.size() + " dipilih");
            });
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, dp(54));
            rowLp.topMargin = dp(2);
            card.addView(row, rowLp);
            View divider = new View(this);
            divider.setBackgroundColor(0xFF30374D);
            card.addView(divider, new LinearLayout.LayoutParams(-1, dp(1)));
        }
        appPickerCardView = card;
        addCardToContent(card);
    }

    private void addSelectedUsage() {
        LinearLayout card = card();
        addSectionLabel(card, "SIKLUS DAN BATAS HARIAN");
        TextView desc = text("Siklus individual: 5 jam penggunaan aktual. Jeda 15 menit mengatur ulang pengali, bukan siklus. Batas harian mengunci satu aplikasi sampai tengah malam.", 12, MUTED, false);
        card.addView(desc);
        List<ResolveInfo> apps = getLaunchableApps();
        boolean any = false;
        for (ResolveInfo info : apps) {
            String pkg = info.activityInfo.packageName;
            if (!selected.contains(pkg)) continue;
            any = true;
            AppUsageState state = AppLimitStore.getState(this, pkg);
            LinearLayout row = horizontal();
            row.setGravity(Gravity.CENTER_VERTICAL);
            ImageView icon = new ImageView(this);
            try { icon.setImageDrawable(info.loadIcon(getPackageManager())); } catch (Exception ignored) { }
            LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(30), dp(30));
            iconLp.rightMargin = dp(10);
            row.addView(icon, iconLp);
            LinearLayout details = new LinearLayout(this);
            details.setOrientation(LinearLayout.VERTICAL);
            String label = info.loadLabel(getPackageManager()).toString();
            details.addView(text(label, 14, WHITE, true));
            String status = state.waitingForReopen ? "Menunggu aplikasi dibuka ulang" :
                AppLimitStore.formatShortDuration(state.cycleActualMs) + " / 05:00 siklus • "
                    + String.format(Locale.US, "%.1fx", ProgressiveCalculator.multiplierAt(state.streakMs));
            details.addView(text(status, 11, MUTED, false));
            details.addView(text("Kontribusi minggu ini: " + AppLimitStore.formatDuration(state.weeklyContributionMs), 10, MUTED, false));
            row.addView(details, new LinearLayout.LayoutParams(0, -2, 1f));
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, -2);
            rowLp.topMargin = dp(14);
            card.addView(row, rowLp);
            int minutes = AppLimitStore.getDailyLimitMinutes(this, pkg);
            String used = AppLimitStore.formatDuration(
                state.dailyUsedOn(LocalDay.key(System.currentTimeMillis())));
            Button limit = button(minutes == 0 ? "Hari ini " + used + " • Atur batas harian"
                : "Hari ini " + used + " / " + AppLimitStore.formatDuration(minutes * 60_000L));
            limit.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF343056));
            limit.setOnClickListener(v -> withPin(() -> chooseDailyLimit(pkg, label)));
            LinearLayout.LayoutParams limitLp = new LinearLayout.LayoutParams(-1, dp(48));
            limitLp.topMargin = dp(6);
            card.addView(limit, limitLp);
        }
        if (!any) {
            TextView empty = text("Belum ada aplikasi yang dipilih.", 12, MUTED, false);
            LinearLayout.LayoutParams e = wrap(); e.topMargin = dp(12); card.addView(empty, e);
        }
        usageCardView = card;
        addCardToContent(card);
    }

    private void chooseDailyLimit(String pkg, String label) {
        final int[] minutes = {0, 15, 30, 45, 60, 90, 120, 180, 240};
        String[] names = new String[minutes.length];
        int current = AppLimitStore.getDailyLimitMinutes(this, pkg);
        int checked = 0;
        for (int i = 0; i < minutes.length; i++) {
            names[i] = minutes[i] == 0 ? "Tanpa batas harian"
                : AppLimitStore.formatDuration(minutes[i] * 60_000L);
            if (minutes[i] == current) checked = i;
        }
        new AlertDialog.Builder(this).setTitle("Batas harian " + label)
            .setSingleChoiceItems(names, checked, (dialog, which) -> {
                AppLimitStore.setDailyLimitMinutes(this, pkg, minutes[which]);
                dialog.dismiss();
                render();
            })
            .setNegativeButton("Batal", null).show();
    }

    private void addScheduleCard() {
        BlockSchedule schedule = AppLimitStore.getSchedule(this);
        LinearLayout card = card();
        addSectionLabel(card, "JAM BLOKIR");
        card.addView(text("Semua aplikasi terpilih ditutup pada jam ini. Jadwal yang melewati tengah malam dihitung dari hari mulainya.",
            12, MUTED, false));
        addToggle(card, "Aktifkan jam blokir", schedule.enabled, on -> saveSchedule(
            new BlockSchedule(on, schedule.startMinute, schedule.endMinute, schedule.days)));
        LinearLayout times = horizontal();
        Button start = button("Mulai " + minuteText(schedule.startMinute));
        Button end = button("Selesai " + minuteText(schedule.endMinute));
        times.addView(start, new LinearLayout.LayoutParams(0, dp(48), 1f));
        LinearLayout.LayoutParams endLp = new LinearLayout.LayoutParams(0, dp(48), 1f);
        endLp.leftMargin = dp(8);
        times.addView(end, endLp);
        LinearLayout.LayoutParams timesLp = wrap(); timesLp.topMargin = dp(8);
        card.addView(times, timesLp);
        start.setOnClickListener(v -> withPin(() -> new TimePickerDialog(this, (view, h, m) -> saveSchedule(
            new BlockSchedule(schedule.enabled, h * 60 + m, schedule.endMinute, schedule.days)),
            schedule.startMinute / 60, schedule.startMinute % 60, true).show()));
        end.setOnClickListener(v -> withPin(() -> new TimePickerDialog(this, (view, h, m) -> saveSchedule(
            new BlockSchedule(schedule.enabled, schedule.startMinute, h * 60 + m, schedule.days)),
            schedule.endMinute / 60, schedule.endMinute % 60, true).show()));

        LinearLayout days = horizontal();
        String[] names = {"Min", "Sen", "Sel", "Rab", "Kam", "Jum", "Sab"};
        for (int i = 0; i < names.length; i++) {
            final int bit = 1 << i;
            boolean on = (schedule.days & bit) != 0;
            TextView day = text(names[i], 12, on ? WHITE : MUTED, true);
            day.setGravity(Gravity.CENTER);
            day.setBackground(roundBg(on ? 0xFF6D55C7 : 0xFF10172A, 0xFF404966, 14));
            day.setContentDescription(names[i] + (on ? ", dipilih" : ", tidak dipilih"));
            day.setOnClickListener(v -> withPin(() -> saveSchedule(new BlockSchedule(schedule.enabled,
                schedule.startMinute, schedule.endMinute, schedule.days ^ bit))));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(44), 1f);
            if (i > 0) lp.leftMargin = dp(4);
            days.addView(day, lp);
        }
        LinearLayout.LayoutParams daysLp = wrap(); daysLp.topMargin = dp(10);
        card.addView(days, daysLp);
        if (schedule.enabled && schedule.startMinute == schedule.endMinute) {
            LinearLayout.LayoutParams warnLp = wrap(); warnLp.topMargin = dp(10);
            card.addView(text("Jam mulai dan selesai sama, jadi jadwal belum berlaku.", 12, 0xFFFCD34D, false), warnLp);
        }
        scheduleCardView = card;
        addCardToContent(card);
    }

    private void saveSchedule(BlockSchedule schedule) {
        AppLimitStore.setSchedule(this, schedule);
        render();
    }

    private void addIslandCard() {
        LinearLayout card = card();
        addSectionLabel(card, "DYNAMIC ISLAND");
        card.addView(text("Ketuk untuk membuka rincian, geser ke atas untuk menyembunyikan, tekan lama untuk ke dashboard. Pada posisi 0, island berada tepat di bawah status bar supaya bisa disentuh.",
            12, MUTED, false));
        CheckBox enabled = checkBox("Tampilkan island", AppLimitStore.isIslandEnabled(this));
        enabled.setOnCheckedChangeListener((b, on) -> AppLimitStore.setIslandEnabled(this, on));
        card.addView(enabled, new LinearLayout.LayoutParams(-1, dp(48)));
        addOffset(card, "Naik atau turun", -48, 120, false);
        addOffset(card, "Kiri atau kanan", -140, 140, true);
        Button preview = button("Lihat contoh");
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(48));
        lp.topMargin = dp(12);
        card.addView(preview, lp);
        preview.setOnClickListener(v -> previewIsland(true));
        islandCardView = card;
        addCardToContent(card);
    }

    private void addOffset(LinearLayout card, String label, int min, int max, boolean horizontal) {
        int value = horizontal ? AppLimitStore.getIslandOffsetX(this) : AppLimitStore.getIslandOffsetY(this);
        TextView caption = text(label + ": " + value, 12, WHITE, true);
        LinearLayout.LayoutParams cp = wrap(); cp.topMargin = dp(10); card.addView(caption, cp);
        SeekBar bar = new SeekBar(this);
        bar.setContentDescription("Posisi island, " + label);
        bar.setMax(max - min);
        bar.setProgress(value - min);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(PURPLE));
        bar.setThumbTintList(android.content.res.ColorStateList.valueOf(PURPLE));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar b, int progress, boolean fromUser) {
                if (!fromUser) return;
                int next = min + progress;
                caption.setText(label + ": " + next);
                AppLimitStore.setIslandOffset(MainActivity.this,
                    horizontal ? next : AppLimitStore.getIslandOffsetX(MainActivity.this),
                    horizontal ? AppLimitStore.getIslandOffsetY(MainActivity.this) : next);
                previewIsland(false);
            }
            @Override public void onStartTrackingTouch(SeekBar b) { }
            @Override public void onStopTrackingTouch(SeekBar b) { }
        });
        card.addView(bar, new LinearLayout.LayoutParams(-1, dp(44)));
    }

    private void previewIsland(boolean withNotice) {
        if (!Settings.canDrawOverlays(this)) {
            toast("Izinkan Display over other apps terlebih dahulu.");
            return;
        }
        if (islandPreview == null) {
            islandPreview = new IslandController(this, () -> islandPreview.hide());
        }
        IslandContent sample = new IslandContent();
        sample.appName = "Contoh aplikasi";
        sample.icon = getApplicationInfo().loadIcon(getPackageManager());
        sample.time = "12:34";
        sample.timeCaption = "Sampai batas harian";
        sample.left = 0.42f;
        sample.row("Hari ini", "0 j 17 m / 0 j 30 m", 0.58f)
            .row("Kuota minggu ini", "9 j 10 m / 40 j 00 m", 0.23f)
            .row("Pengali saat ini", "1,5x", -1f);
        if (withNotice) islandPreview.notice(sample, "Contoh aplikasi", "Sisa 12 menit sampai batas harian");
        else islandPreview.show(sample);
    }

    private void addPinCard() {
        boolean hasPin = AppLimitStore.hasPin(this);
        LinearLayout card = card();
        addSectionLabel(card, "PIN PENGATURAN");
        card.addView(text(hasPin
            ? "PIN diminta sebelum melepas aplikasi, melonggarkan batas, menghentikan monitoring, atau memakai buka darurat."
            : "Tanpa PIN, batas bisa dilonggarkan kapan saja. Pasang PIN, atau minta orang lain yang membuatnya.",
            12, MUTED, false));
        TextView forgot = text("PIN yang lupa tidak bisa dipulihkan. Satu-satunya jalan adalah menghapus data aplikasi.", 11, 0xFFFCD34D, false);
        LinearLayout.LayoutParams fp = wrap(); fp.topMargin = dp(8); card.addView(forgot, fp);
        Button set = button(hasPin ? "Ganti PIN" : "Buat PIN");
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(48));
        lp.topMargin = dp(12);
        card.addView(set, lp);
        set.setOnClickListener(v -> withPin(this::createPin));
        if (hasPin) {
            Button remove = button("Hapus PIN");
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, dp(48));
            rp.topMargin = dp(8);
            card.addView(remove, rp);
            remove.setOnClickListener(v -> withPin(() -> {
                AppLimitStore.clearPin(this);
                toast("PIN dihapus.");
                render();
            }));
        }
        pinCardView = card;
        addCardToContent(card);
    }

    private interface OnToggle { void changed(boolean on); }

    /** A checkbox that only changes after the PIN is accepted. */
    private void addToggle(LinearLayout card, String label, boolean value, OnToggle action) {
        CheckBox box = checkBox(label, value);
        box.setOnClickListener(v -> {
            boolean wanted = box.isChecked();
            box.setChecked(value);
            withPin(() -> action.changed(wanted));
        });
        card.addView(box, new LinearLayout.LayoutParams(-1, dp(48)));
    }

    private CheckBox checkBox(String label, boolean checked) {
        CheckBox box = new CheckBox(this);
        box.setText(label);
        box.setTextColor(WHITE);
        box.setTextSize(14);
        box.setButtonTintList(new android.content.res.ColorStateList(
            new int[][]{new int[]{android.R.attr.state_checked}, new int[]{}},
            new int[]{PURPLE, MUTED}));
        box.setChecked(checked);
        return box;
    }

    private static String minuteText(int minuteOfDay) {
        return String.format(Locale.US, "%02d:%02d", minuteOfDay / 60, minuteOfDay % 60);
    }

    private List<ResolveInfo> getLaunchableApps() {
        if (launchableApps != null) return launchableApps;
        Intent intent = new Intent(Intent.ACTION_MAIN, null);
        intent.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> result = getPackageManager().queryIntentActivities(intent, 0);
        String own = getPackageName();
        List<ResolveInfo> filtered = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        Set<String> criticalPackages = getCriticalPackages();
        for (ResolveInfo r : result) {
            if (r.activityInfo == null) continue;
            String pkg = r.activityInfo.packageName;
            if (pkg.equals(own) || criticalPackages.contains(pkg) || !seen.add(pkg)) continue;
            filtered.add(r);
        }
        Collections.sort(filtered, new Comparator<ResolveInfo>() {
            @Override public int compare(ResolveInfo a, ResolveInfo b) {
                return a.loadLabel(getPackageManager()).toString().compareToIgnoreCase(
                    b.loadLabel(getPackageManager()).toString());
            }
        });
        launchableApps = filtered;
        return filtered;
    }

    private Set<String> getCriticalPackages() {
        Set<String> blocked = new HashSet<>();
        String[] fixed = {
            "com.android.settings", "com.android.systemui", "com.miui.securitycenter",
            "com.miui.home", "com.mi.android.globallauncher", "com.android.packageinstaller",
            "com.google.android.packageinstaller", "com.android.permissioncontroller",
            "com.google.android.permissioncontroller", "com.android.phone",
            "com.android.dialer", "com.google.android.dialer"
        };
        Collections.addAll(blocked, fixed);
        Intent home = new Intent(Intent.ACTION_MAIN);
        home.addCategory(Intent.CATEGORY_HOME);
        List<ResolveInfo> launchers = getPackageManager().queryIntentActivities(home, 0);
        for (ResolveInfo info : launchers) {
            if (info.activityInfo != null) blocked.add(info.activityInfo.packageName);
        }
        return blocked;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(17), dp(17), dp(17), dp(17));
        GradientDrawable auroraCard = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{0xF0252947, 0xF0192038, 0xF0141D31});
        auroraCard.setCornerRadius(dp(18));
        auroraCard.setStroke(dp(1), 0x665E5A91);
        c.setBackground(auroraCard);
        return c;
    }

    private void addCardToContent(LinearLayout c) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(16);
        content.addView(c, lp);
    }

    private void addSectionLabel(LinearLayout parent, String label) {
        TextView tv = text(label, 11, PURPLE, true);
        tv.setLetterSpacing(0.08f);
        LinearLayout.LayoutParams lp = wrap();
        lp.bottomMargin = dp(12);
        parent.addView(tv, lp);
    }

    private TextView text(String value, float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }

    private LinearLayout horizontal() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        return l;
    }

    private Button button(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextColor(WHITE);
        b.setTextSize(13);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF6D55C7));
        return b;
    }

    private GradientDrawable roundBg(int color, int stroke, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        d.setStroke(dp(1), stroke);
        return d;
    }

    private LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(-1, -2);
    }

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void toast(String value) {
        Toast.makeText(this, value, Toast.LENGTH_LONG).show();
    }
}
