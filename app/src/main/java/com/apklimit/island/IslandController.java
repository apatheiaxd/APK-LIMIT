package com.apklimit.island;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.view.DisplayCutout;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.WindowMetrics;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.apklimit.core.AppLimitStore;
import com.apklimit.island.IslandStateMachine.Input;
import com.apklimit.island.IslandStateMachine.State;

/**
 * The floating "dynamic island": a small pill with a countdown that opens into a panel.
 *
 * The window itself changes size on each animation frame with an overshoot, so the area
 * around the pill never blocks touches. That technique, the collapse on an outside touch
 * and hiding in landscape come from Smart Edge (MIT, see THIRD_PARTY_NOTICES).
 */
public final class IslandController {
    private static final long EXPANDED_TIMEOUT_MS = 8000L;
    private static final long NOTICE_MS = 3500L;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int MUTED = 0xFFA3ABC2;

    private final Context context;
    private final WindowManager windowManager;
    private final Runnable openDashboard;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable timeout = () -> dispatch(Input.TIMEOUT);

    private State state = State.HIDDEN;
    private IslandContent content = new IslandContent();
    private FrameLayout pill;
    private WindowManager.LayoutParams params;
    private boolean attached;
    private ValueAnimator animator;
    private View shown;

    private LinearLayout compact;
    private RingView compactRing;
    private TextView compactTime;
    private LinearLayout peek;
    private RingView peekRing;
    private TextView peekTitle;
    private TextView peekText;
    private LinearLayout expanded;
    private RingView expandedRing;
    private TextView expandedName;
    private TextView expandedCaption;
    private TextView expandedTime;
    private LinearLayout rows;

    public IslandController(Context context, Runnable openDashboard) {
        this.context = context;
        this.openDashboard = openDashboard;
        this.windowManager = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
    }

    /** Shows the island, or refreshes its numbers when it is already visible. */
    public void show(IslandContent next) {
        content = next;
        if (state == State.HIDDEN) dispatch(Input.SHOW);
        else render(false);
    }

    /** Opens the island briefly with a message. */
    public void notice(IslandContent next, String title, String text) {
        content = next;
        ensureViews();
        peekTitle.setText(title);
        peekText.setText(text);
        dispatch(Input.NOTICE);
    }

    public void hide() {
        dispatch(Input.HIDE);
    }

    /** Re-applies position settings and orientation. */
    public void refreshPosition() {
        render(false);
    }

    private void dispatch(Input input) {
        State next = IslandStateMachine.next(state, input);
        boolean changed = next != state;
        state = next;
        handler.removeCallbacks(timeout);
        if (state == State.EXPANDED) handler.postDelayed(timeout, EXPANDED_TIMEOUT_MS);
        if (state == State.PEEK) handler.postDelayed(timeout, NOTICE_MS);
        render(changed);
    }

    private boolean visible() {
        if (state == State.HIDDEN || state == State.DISMISSED) return false;
        // Stay out of the way of full-screen video and games, except for warnings.
        boolean landscape = context.getResources().getConfiguration().orientation
            == Configuration.ORIENTATION_LANDSCAPE;
        return !landscape || state != State.COMPACT;
    }

    private void render(boolean animate) {
        if (!visible()) {
            detach();
            return;
        }
        ensureViews();
        bind();
        LinearLayout target = state == State.EXPANDED ? expanded : state == State.PEEK ? peek : compact;
        Rect bounds = targetBounds(target);
        boolean entering = !attached;
        if (entering && !attach(bounds)) return;
        if (shown != target) {
            for (View v : new View[]{compact, peek, expanded}) {
                v.animate().cancel();
                v.setVisibility(v == target ? View.VISIBLE : View.GONE);
            }
            target.setAlpha(0f);
            target.animate().alpha(1f).setDuration(220L).start();
            shown = target;
        }
        if (entering) {
            pill.setScaleX(0.5f);
            pill.setScaleY(0.5f);
            pill.setAlpha(0f);
            pill.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(260L)
                .setInterpolator(new DecelerateInterpolator()).start();
        } else if (animate) {
            animateTo(bounds);
        } else if (animator == null) {
            apply(bounds.left, bounds.top, bounds.width(), bounds.height());
        }
    }

    private Rect targetBounds(LinearLayout target) {
        Screen screen = readScreen();
        int margin = dp(12);
        int maxWidth = screen.width - 2 * margin;
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) target.getLayoutParams();
        int width;
        if (target == expanded) {
            width = Math.min(maxWidth, dp(380));
            target.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        } else {
            target.measure(View.MeasureSpec.makeMeasureSpec(maxWidth, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            width = target.getMeasuredWidth();
        }
        int height = target.getMeasuredHeight();
        if (lp.width != width || lp.height != height) {
            lp.width = width;
            lp.height = height;
            target.setLayoutParams(lp);
        }
        int left = IslandPlacement.left(screen.width, width, screen.cutoutCenterX,
            dp(AppLimitStore.getIslandOffsetX(context)), margin);
        int top = IslandPlacement.top(screen.safeTop, dp(4),
            dp(AppLimitStore.getIslandOffsetY(context)), screen.height / 2);
        return new Rect(left, top, left + width, top + height);
    }

    private void animateTo(Rect to) {
        if (animator != null) animator.cancel();
        final int x = params.x, y = params.y, w = params.width, h = params.height;
        boolean growing = to.height() > h;
        ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(growing ? 420L : 300L);
        a.setInterpolator(growing ? new OvershootInterpolator(1.1f) : new DecelerateInterpolator());
        a.addUpdateListener(v -> {
            float f = (float) v.getAnimatedValue();
            apply(lerp(x, to.left, f), lerp(y, to.top, f),
                lerp(w, to.width(), f), lerp(h, to.height(), f));
        });
        a.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) {
                if (animator == animation) animator = null;
            }
        });
        animator = a;
        a.start();
    }

    private static int lerp(int from, int to, float f) {
        return Math.round(from + (to - from) * f);
    }

    private void apply(int x, int y, int width, int height) {
        if (!attached) return;
        int safeWidth = Math.max(1, width);
        int safeHeight = Math.max(1, height);
        if (params.x == x && params.y == y && params.width == safeWidth
                && params.height == safeHeight) return;
        params.x = x;
        params.y = y;
        params.width = safeWidth;
        params.height = safeHeight;
        try {
            windowManager.updateViewLayout(pill, params);
        } catch (IllegalArgumentException e) {
            attached = false;
        }
    }

    private boolean attach(Rect bounds) {
        params = new WindowManager.LayoutParams(bounds.width(), bounds.height(),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.START;
        params.x = bounds.left;
        params.y = bounds.top;
        params.setTitle("APK Limit Island");
        useWholeScreen(params);
        try {
            windowManager.addView(pill, params);
            attached = true;
        } catch (RuntimeException e) {
            // The overlay permission can be revoked at any moment; the service stops itself.
            attached = false;
        }
        return attached;
    }

    /** Lets an overlay be placed from the very top of the screen, next to the camera. */
    public static void useWholeScreen(WindowManager.LayoutParams p) {
        if (Build.VERSION.SDK_INT >= 30) {
            p.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            p.setFitInsetsTypes(0);
        } else if (Build.VERSION.SDK_INT >= 28) {
            p.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
    }

    private void detach() {
        if (animator != null) animator.cancel();
        animator = null;
        if (attached) {
            try { windowManager.removeViewImmediate(pill); }
            catch (IllegalArgumentException ignored) { }
        }
        attached = false;
        shown = null;
    }

    private void bind() {
        compactRing.set(content.icon, content.left, content.accent);
        compactTime.setText(content.time);
        compactTime.setTextColor(content.accent);
        peekRing.set(content.icon, content.left, content.accent);
        expandedRing.set(content.icon, content.left, content.accent);
        expandedName.setText(content.appName);
        expandedCaption.setText(content.timeCaption);
        expandedTime.setText(content.time);
        expandedTime.setTextColor(content.accent);
        while (rows.getChildCount() < content.rows.size()) rows.addView(new RowView(context));
        for (int i = 0; i < rows.getChildCount(); i++) {
            RowView view = (RowView) rows.getChildAt(i);
            boolean used = i < content.rows.size();
            view.setVisibility(used ? View.VISIBLE : View.GONE);
            if (used) view.bind(content.rows.get(i), content.accent);
        }
        pill.setContentDescription(content.appName + ", " + content.timeCaption + " " + content.time);
    }

    @SuppressLint("ClickableViewAccessibility")
    private void ensureViews() {
        if (pill != null) return;
        pill = new FrameLayout(context);
        GradientDrawable background = new GradientDrawable();
        background.setColor(0xFF05060A);
        background.setCornerRadius(dp(26));
        background.setStroke(dp(1), 0x33FFFFFF);
        pill.setBackground(background);
        pill.setClipToOutline(true);

        compact = group(LinearLayout.HORIZONTAL, 7, 6, 13, 6);
        compactRing = new RingView(context);
        compact.addView(compactRing, new LinearLayout.LayoutParams(dp(24), dp(24)));
        compactTime = label(13, WHITE, true);
        LinearLayout.LayoutParams timeLp = new LinearLayout.LayoutParams(-2, -2);
        timeLp.leftMargin = dp(9);
        compact.addView(compactTime, timeLp);

        peek = group(LinearLayout.HORIZONTAL, 11, 10, 20, 10);
        peekRing = new RingView(context);
        peek.addView(peekRing, new LinearLayout.LayoutParams(dp(36), dp(36)));
        LinearLayout message = new LinearLayout(context);
        message.setOrientation(LinearLayout.VERTICAL);
        peekTitle = label(14, WHITE, true);
        peekText = label(12, MUTED, false);
        message.addView(peekTitle);
        message.addView(peekText);
        LinearLayout.LayoutParams messageLp = new LinearLayout.LayoutParams(-2, -2);
        messageLp.leftMargin = dp(12);
        peek.addView(message, messageLp);

        expanded = group(LinearLayout.VERTICAL, 18, 16, 18, 16);
        LinearLayout header = new LinearLayout(context);
        header.setGravity(Gravity.CENTER_VERTICAL);
        expandedRing = new RingView(context);
        header.addView(expandedRing, new LinearLayout.LayoutParams(dp(46), dp(46)));
        LinearLayout names = new LinearLayout(context);
        names.setOrientation(LinearLayout.VERTICAL);
        expandedName = label(16, WHITE, true);
        expandedCaption = label(12, MUTED, false);
        names.addView(expandedName);
        names.addView(expandedCaption);
        LinearLayout.LayoutParams namesLp = new LinearLayout.LayoutParams(0, -2, 1f);
        namesLp.leftMargin = dp(12);
        namesLp.rightMargin = dp(10);
        header.addView(names, namesLp);
        expandedTime = label(24, WHITE, true);
        header.addView(expandedTime);
        expanded.addView(header, new LinearLayout.LayoutParams(-1, -2));
        rows = new LinearLayout(context);
        rows.setOrientation(LinearLayout.VERTICAL);
        expanded.addView(rows, new LinearLayout.LayoutParams(-1, -2));
        TextView dashboard = label(13, WHITE, true);
        dashboard.setText("Buka dashboard");
        dashboard.setGravity(Gravity.CENTER);
        GradientDrawable button = new GradientDrawable();
        button.setColor(0xFF6D55C7);
        button.setCornerRadius(dp(20));
        dashboard.setBackground(button);
        dashboard.setOnClickListener(v -> {
            dispatch(Input.TIMEOUT);
            openDashboard.run();
        });
        LinearLayout.LayoutParams buttonLp = new LinearLayout.LayoutParams(-1, dp(44));
        buttonLp.topMargin = dp(16);
        expanded.addView(dashboard, buttonLp);

        for (LinearLayout v : new LinearLayout[]{compact, peek, expanded}) {
            v.setVisibility(View.GONE);
            pill.addView(v, new FrameLayout.LayoutParams(-2, -2,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL));
        }

        GestureDetector gestures = new GestureDetector(context,
            new GestureDetector.SimpleOnGestureListener() {
                @Override public boolean onDown(MotionEvent e) { return true; }
                @Override public boolean onSingleTapUp(MotionEvent e) {
                    dispatch(Input.TAP);
                    return true;
                }
                @Override public void onLongPress(MotionEvent e) {
                    dispatch(Input.TIMEOUT);
                    openDashboard.run();
                }
                @Override public boolean onFling(MotionEvent a, MotionEvent b, float vx, float vy) {
                    if (Math.abs(vy) <= Math.abs(vx)) return false;
                    dispatch(vy < 0 ? Input.SWIPE_UP : Input.SWIPE_DOWN);
                    return true;
                }
            }, handler);
        pill.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_OUTSIDE) {
                if (state == State.EXPANDED) dispatch(Input.TOUCH_OUTSIDE);
                return false;
            }
            return gestures.onTouchEvent(event);
        });
    }

    private LinearLayout group(int orientation, int left, int top, int right, int bottom) {
        LinearLayout l = new LinearLayout(context);
        l.setOrientation(orientation);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.setPadding(dp(left), dp(top), dp(right), dp(bottom));
        return l;
    }

    private TextView label(float size, int color, boolean bold) {
        TextView t = new TextView(context);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        // Equal-width digits keep the pill from wobbling every second.
        t.setFontFeatureSettings("tnum");
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }

    private int dp(float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private static final class Screen {
        int width;
        int height;
        int safeTop;
        int cutoutCenterX = -1;
    }

    private Screen readScreen() {
        Screen s = new Screen();
        if (Build.VERSION.SDK_INT >= 30) {
            WindowMetrics metrics = windowManager.getMaximumWindowMetrics();
            s.width = metrics.getBounds().width();
            s.height = metrics.getBounds().height();
            WindowInsets insets = metrics.getWindowInsets();
            s.safeTop = insets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()
                | WindowInsets.Type.displayCutout()).top;
            DisplayCutout cutout = insets.getDisplayCutout();
            if (cutout != null && !cutout.getBoundingRectTop().isEmpty()) {
                s.cutoutCenterX = cutout.getBoundingRectTop().centerX();
            }
        } else {
            DisplayMetrics metrics = new DisplayMetrics();
            windowManager.getDefaultDisplay().getRealMetrics(metrics);
            s.width = metrics.widthPixels;
            s.height = metrics.heightPixels;
            s.safeTop = dp(24);
        }
        return s;
    }

    /** One limit in the opened island: name, numbers and a usage bar. */
    private final class RowView extends LinearLayout {
        private final TextView name = label(12, MUTED, false);
        private final TextView value = label(12, WHITE, true);
        private final ProgressBar bar;

        RowView(Context context) {
            super(context);
            setOrientation(VERTICAL);
            setPadding(0, dp(12), 0, 0);
            LinearLayout line = new LinearLayout(context);
            line.addView(name, new LayoutParams(0, -2, 1f));
            line.addView(value);
            addView(line, new LayoutParams(-1, -2));
            bar = new ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal);
            bar.setMax(1000);
            bar.setProgressBackgroundTintList(
                android.content.res.ColorStateList.valueOf(0xFF343950));
            LayoutParams lp = new LayoutParams(-1, dp(5));
            lp.topMargin = dp(5);
            addView(bar, lp);
        }

        void bind(IslandContent.Row row, int accent) {
            name.setText(row.label);
            value.setText(row.value);
            bar.setVisibility(row.used < 0f ? GONE : VISIBLE);
            bar.setProgress(Math.round(Math.max(0f, Math.min(1f, row.used)) * 1000f));
            bar.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));
        }
    }
}
