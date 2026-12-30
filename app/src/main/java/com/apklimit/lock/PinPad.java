package com.apklimit.lock;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.apklimit.core.PinHasher;

/** Number pad used by the dashboard and by the lock screen, where no keyboard is available. */
public final class PinPad extends LinearLayout {
    public interface OnSubmit {
        /** Returns an error to show, or null when the PIN was handled. */
        String submit(String pin);
    }

    private static final String DELETE = "⌫";
    private static final String OK = "OK";
    private final StringBuilder digits = new StringBuilder();
    private final TextView title;
    private final TextView dots;
    private final TextView error;
    private OnSubmit onSubmit;

    public PinPad(Context context) {
        super(context);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);
        title = label(16, 0xFFFFFFFF);
        addView(title, new LayoutParams(-1, -2));
        dots = label(26, 0xFFC4B5FD);
        addView(dots, new LayoutParams(-1, dp(44)));
        error = label(12, 0xFFFCA5A5);
        addView(error, new LayoutParams(-1, dp(20)));
        String[][] keys = {{"1", "2", "3"}, {"4", "5", "6"}, {"7", "8", "9"}, {DELETE, "0", OK}};
        for (String[] line : keys) {
            LinearLayout row = new LinearLayout(context);
            row.setGravity(Gravity.CENTER);
            for (String key : line) {
                TextView b = label(key.equals(OK) ? 16 : 20, 0xFFFFFFFF);
                b.setText(key);
                b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
                GradientDrawable bg = new GradientDrawable();
                bg.setColor(key.equals(OK) ? 0xFF6D55C7 : 0xFF24213D);
                bg.setCornerRadius(dp(26));
                b.setBackground(bg);
                if (key.equals(DELETE)) b.setContentDescription("Hapus satu angka");
                b.setOnClickListener(v -> press(key));
                LayoutParams lp = new LayoutParams(dp(76), dp(52));
                lp.setMargins(dp(6), dp(5), dp(6), dp(5));
                row.addView(b, lp);
            }
            addView(row, new LayoutParams(-1, -2));
        }
        refresh();
    }

    public void ask(String prompt, OnSubmit action) {
        title.setText(prompt);
        error.setText("");
        digits.setLength(0);
        onSubmit = action;
        refresh();
    }

    private void press(String key) {
        if (key.equals(OK)) {
            submit();
            return;
        }
        error.setText("");
        if (key.equals(DELETE)) {
            if (digits.length() > 0) digits.setLength(digits.length() - 1);
        } else if (digits.length() < PinHasher.MAX_LENGTH) {
            digits.append(key);
        }
        refresh();
    }

    private void submit() {
        String pin = digits.toString();
        if (!PinHasher.isValidPin(pin)) {
            error.setText("PIN berisi 4 sampai 8 angka.");
            return;
        }
        digits.setLength(0);
        refresh();
        String message = onSubmit == null ? null : onSubmit.submit(pin);
        if (message != null) error.setText(message);
    }

    private void refresh() {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < Math.max(PinHasher.MIN_LENGTH, digits.length()); i++) {
            text.append(i < digits.length() ? "● " : "○ ");
        }
        dots.setText(text.toString().trim());
        dots.setContentDescription(digits.length() + " angka terisi");
    }

    private TextView label(float size, int color) {
        TextView t = new TextView(getContext());
        t.setTextSize(size);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
