package com.apklimit;

import android.app.AppOpsManager;
import android.app.Activity;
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
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import com.apklimit.core.AppLimitStore;
import com.apklimit.core.AppUsageState;
import com.apklimit.core.ProgressiveCalculator;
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

    private void render() {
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
        content.setPadding(dp(20), dp(22), dp(20), dp(34));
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

        TextView footer = text("v0.7.0 • AURORA • Local-first", 11, MUTED, false);
        footer.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams footerLp = wrap();
        footerLp.topMargin = dp(24);
        content.addView(footer, footerLp);
    }

    private void addQuickNavigation() {
        LinearLayout rail = horizontal();
        rail.setGravity(Gravity.CENTER_VERTICAL);
        String[] labels = {"Ringkasan", "Analitik", "Riwayat", "Monitoring", "Pengaturan", "Aplikasi", "Siklus", "Panduan"};
        int[] targets = {0, 1, 2, 3, 4, 5, 6, 7};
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
                stopService(new Intent(this, AppMonitorService.class));
                render();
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
            toast("Permintaan monitoring dikirim.");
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
        save.setOnClickListener(v -> saveWeeklySettings());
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

            CheckBox check = new CheckBox(this);
            check.setText(info.loadLabel(getPackageManager()).toString());
            check.setTextColor(WHITE);
            check.setTextSize(14);
            check.setButtonTintList(new android.content.res.ColorStateList(
                new int[][]{new int[]{android.R.attr.state_checked}, new int[]{}},
                new int[]{PURPLE, MUTED}));
            check.setChecked(selected.contains(pkg));
            row.addView(check, new LinearLayout.LayoutParams(0, -2, 1f));
            check.setOnCheckedChangeListener((button, isChecked) -> {
                if (isChecked) selected.add(pkg); else selected.remove(pkg);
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
        addSectionLabel(card, "APP CYCLE & CONTRIBUTION");
        TextView desc = text("Siklus individual: 5 jam penggunaan aktual. Jeda 15 menit mengatur ulang streak progresif, bukan siklus 5 jam.", 12, MUTED, false);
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
        }
        if (!any) {
            TextView empty = text("Belum ada aplikasi yang dipilih.", 12, MUTED, false);
            LinearLayout.LayoutParams e = wrap(); e.topMargin = dp(12); card.addView(empty, e);
        }
        usageCardView = card;
        addCardToContent(card);
    }

    private List<ResolveInfo> getLaunchableApps() {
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
