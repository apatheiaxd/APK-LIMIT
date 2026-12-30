package com.apklimit.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Lightweight, dependency-free first-run guide for the APK-LIMIT dashboard. */
public final class TourGuide {
    private static final String PREFS = "apk_limit_tour";
    private static final String KEY_COMPLETED = "completed_v1";
    private static final int PURPLE = Color.rgb(167, 139, 250);
    private static final String[][] STEPS = {
        {"Selamat datang", "APK-LIMIT membantu mengelola penggunaan aplikasi melalui siklus penggunaan dan satu kuota mingguan bersama."},
        {"Ringkasan mingguan", "Kartu Weekly Allowance menunjukkan waktu berbobot yang sudah terpakai, batas mingguan, sisa kuota, dan jadwal reset."},
        {"Pilih aplikasi", "Pilih aplikasi yang ingin dipantau. Hanya aplikasi terpilih yang masuk perhitungan APK-LIMIT."},
        {"Siklus per aplikasi", "Setiap aplikasi memiliki siklus maksimal 5 jam penggunaan aktual. Siklus penuh menunggu aplikasi ditinggalkan lalu dibuka kembali."},
        {"Multiplier progresif", "Kontribusi kuota bertambah 0,5× setiap 5 menit penggunaan berkelanjutan. Jeda tidak aktif 15 menit mengembalikan streak ke 1×."},
        {"Kuota bersama", "Semua aplikasi terpilih memakai satu anggaran mingguan. Saat kuota habis, aplikasi terpilih akan dibatasi sampai reset."},
        {"Monitoring dan izin", "Monitoring memerlukan Usage Access dan izin tampil di atas aplikasi. Aktifkan keduanya melalui tombol izin di bagian Monitoring."},
        {"Batas harian dan jam blokir", "Tiap aplikasi bisa punya batas harian sendiri. Jam blokir menutup semua aplikasi terpilih, misalnya dari malam sampai pagi."},
        {"PIN dan buka darurat", "PIN mencegah batas dilonggarkan begitu saja. Saat terkunci, buka darurat memberi 5 menit, paling banyak 2 kali sehari."},
        {"Dynamic island", "Pil di atas layar menghitung mundur sampai aplikasi terkunci. Ketuk untuk rincian, geser ke atas untuk menyembunyikan, tekan lama untuk ke dashboard."}
    };

    private TourGuide() { }

    public static boolean shouldShow(Context context) {
        return !context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_COMPLETED, false);
    }

    public static void show(Activity activity) {
        if (activity == null || activity.isFinishing()) return;
        final int[] index = {0};
        final AlertDialog dialog = new AlertDialog.Builder(activity).create();
        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(activity, 24), dp(activity, 22), dp(activity, 24), dp(activity, 18));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{0xFF211D3B, 0xFF111A30});
        bg.setCornerRadius(dp(activity, 22));
        panel.setBackground(bg);

        TextView eyebrow = new TextView(activity);
        eyebrow.setText("APK-LIMIT  •  PANDUAN");
        eyebrow.setTextColor(PURPLE);
        eyebrow.setTextSize(10);
        eyebrow.setLetterSpacing(.12f);
        eyebrow.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        panel.addView(eyebrow);

        TextView title = new TextView(activity);
        title.setTextColor(Color.WHITE);
        title.setTextSize(22);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(-1, -2);
        titleLp.topMargin = dp(activity, 14);
        panel.addView(title, titleLp);

        TextView body = new TextView(activity);
        body.setTextColor(0xFFD5D8E6);
        body.setTextSize(14);
        body.setLineSpacing(dp(activity, 4), 1f);
        LinearLayout.LayoutParams bodyLp = new LinearLayout.LayoutParams(-1, -2);
        bodyLp.topMargin = dp(activity, 10);
        panel.addView(body, bodyLp);

        TextView progress = new TextView(activity);
        progress.setTextColor(0xFFAAAFC4);
        progress.setTextSize(11);
        LinearLayout.LayoutParams progressLp = new LinearLayout.LayoutParams(-1, -2);
        progressLp.topMargin = dp(activity, 20);
        panel.addView(progress, progressLp);

        LinearLayout actions = new LinearLayout(activity);
        actions.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams actionsLp = new LinearLayout.LayoutParams(-1, -2);
        actionsLp.topMargin = dp(activity, 14);
        panel.addView(actions, actionsLp);

        TextView skip = action(activity, "Lewati", false);
        TextView next = action(activity, "Lanjut", true);
        actions.addView(skip);
        LinearLayout.LayoutParams nextLp = new LinearLayout.LayoutParams(-2, -2);
        nextLp.leftMargin = dp(activity, 8);
        actions.addView(next, nextLp);

        Runnable render = () -> {
            title.setText(STEPS[index[0]][0]);
            body.setText(STEPS[index[0]][1]);
            progress.setText("LANGKAH " + (index[0] + 1) + " DARI " + STEPS.length);
            next.setText(index[0] == STEPS.length - 1 ? "Selesai" : "Lanjut");
        };
        Runnable complete = () -> {
            activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_COMPLETED, true).apply();
            dialog.dismiss();
        };
        skip.setOnClickListener(v -> complete.run());
        next.setOnClickListener(v -> {
            if (index[0] >= STEPS.length - 1) complete.run();
            else { index[0]++; render.run(); }
        });
        dialog.setView(panel);
        // Back/outside cancellation is not completion. The first-run guide remains
        // available until the user explicitly chooses Skip or reaches Done.
        dialog.setCancelable(true);
        render.run();
        dialog.show();
        dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
    }

    private static TextView action(Context c, String label, boolean primary) {
        TextView view = new TextView(c);
        view.setText(label);
        view.setTextSize(13);
        view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        view.setTextColor(primary ? 0xFF171329 : 0xFFE4E0F5);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(c, 18), dp(c, 11), dp(c, 18), dp(c, 11));
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(primary ? PURPLE : 0xFF34304D);
        shape.setCornerRadius(dp(c, 14));
        view.setBackground(shape);
        view.setClickable(true);
        view.setFocusable(true);
        return view;
    }
    private static int dp(Context c, int value) { return Math.round(value * c.getResources().getDisplayMetrics().density); }
}
