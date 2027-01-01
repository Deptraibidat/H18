package com.personal.pcruntime;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

/**
 * Fullscreen H18 waiting/loading overlay shown while preparing container & booting Wine/Box64.
 * Matches the user's requested layout: H18 Player header, game title, animated blue progress bar,
 * live status line, continuous elapsed timer ("Đã chờ m:ss"), first-launch cache note, and
 * top-right "Ẩn ×" dismiss pill.
 */
public class GameLoadingOverlayView extends FrameLayout {
    private static final long TIMER_TICK_MS = 1000L;

    private final TextView gameTitleView;
    private final TextView statusView;
    private final TextView elapsedView;
    private final TextView dismissButton;
    private final IndeterminateBarView progressBar;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final long startElapsedRealtimeMs;

    private boolean running = false;
    private boolean dismissed = false;
    private Runnable onDismiss;

    private final Runnable timerTick = new Runnable() {
        @Override
        public void run() {
            if (!running || dismissed) return;
            updateElapsedText();
            handler.postDelayed(this, TIMER_TICK_MS);
        }
    };

    public GameLoadingOverlayView(Context context, String gameName, long startElapsedRealtimeMs) {
        super(context);
        this.startElapsedRealtimeMs = startElapsedRealtimeMs > 0L
                ? startElapsedRealtimeMs
                : SystemClock.elapsedRealtime();

        setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
        GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Color.parseColor("#0D0A1A"), Color.parseColor("#070910"), Color.parseColor("#04060B")}
        );
        setBackground(bg);
        setClickable(true);
        setFocusable(true);

        float dp = getResources().getDisplayMetrics().density;

        // Top-right "Ẩn ×" dismiss pill
        dismissButton = new TextView(context);
        dismissButton.setText("Ẩn  ×");
        dismissButton.setTextColor(Color.parseColor("#F2F5F7"));
        dismissButton.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        dismissButton.setGravity(Gravity.CENTER);
        dismissButton.setPadding((int) (18 * dp), (int) (8 * dp), (int) (18 * dp), (int) (8 * dp));
        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setColor(Color.parseColor("#CC242B38"));
        pillBg.setStroke(Math.max(1, (int) (1 * dp)), Color.parseColor("#374151"));
        pillBg.setCornerRadius(999f);
        dismissButton.setBackground(pillBg);
        dismissButton.setOnClickListener(v -> dismiss());
        FrameLayout.LayoutParams dismissLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.END
        );
        dismissLp.topMargin = (int) (20 * dp);
        dismissLp.rightMargin = (int) (24 * dp);
        addView(dismissButton, dismissLp);

        // Centered loading content
        LinearLayout center = new LinearLayout(context);
        center.setOrientation(LinearLayout.VERTICAL);
        center.setGravity(Gravity.CENTER_HORIZONTAL);
        center.setPadding((int) (24 * dp), (int) (24 * dp), (int) (24 * dp), (int) (24 * dp));

        TextView brandView = new TextView(context);
        brandView.setText("H18 Player");
        brandView.setTextColor(Color.parseColor("#4DB8FF"));
        brandView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        brandView.setTypeface(Typeface.DEFAULT_BOLD);
        brandView.setGravity(Gravity.CENTER);
        center.addView(brandView);

        gameTitleView = new TextView(context);
        gameTitleView.setText(gameName != null && !gameName.trim().isEmpty() ? gameName.trim() : "H18 PC Runtime");
        gameTitleView.setTextColor(Color.parseColor("#F2F5F7"));
        gameTitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f);
        gameTitleView.setTypeface(Typeface.DEFAULT_BOLD);
        gameTitleView.setSingleLine(true);
        gameTitleView.setEllipsize(TextUtils.TruncateAt.END);
        gameTitleView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        titleLp.topMargin = (int) (6 * dp);
        center.addView(gameTitleView, titleLp);

        progressBar = new IndeterminateBarView(context);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                (int) (280 * dp),
                (int) (4 * dp)
        );
        barLp.topMargin = (int) (20 * dp);
        center.addView(progressBar, barLp);

        statusView = new TextView(context);
        statusView.setText("Đang khởi động Wine...");
        statusView.setTextColor(Color.parseColor("#F2F5F7"));
        statusView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        statusView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        statusLp.topMargin = (int) (18 * dp);
        center.addView(statusView, statusLp);

        elapsedView = new TextView(context);
        elapsedView.setTextColor(Color.parseColor("#9AA5B1"));
        elapsedView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        elapsedView.setTypeface(Typeface.MONOSPACE);
        elapsedView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams elapsedLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        elapsedLp.topMargin = (int) (6 * dp);
        center.addView(elapsedView, elapsedLp);

        TextView noteView = new TextView(context);
        noteView.setText("Lần đầu mở game có thể mất vài phút (Wine, Box64 tạo bộ nhớ đệm).");
        noteView.setTextColor(Color.parseColor("#8B949E"));
        noteView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        noteView.setGravity(Gravity.CENTER);
        noteView.setMaxWidth((int) (360 * dp));
        LinearLayout.LayoutParams noteLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        noteLp.topMargin = (int) (18 * dp);
        center.addView(noteView, noteLp);

        FrameLayout.LayoutParams centerLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
        );
        addView(center, centerLp);

        updateElapsedText();
    }

    public static String formatElapsed(long elapsedMs) {
        long clampedSec = Math.max(0L, elapsedMs / 1000L);
        long minutes = clampedSec / 60L;
        long seconds = clampedSec % 60L;
        return String.format(Locale.US, "Đã chờ %d:%02d", minutes, seconds);
    }

    public void setStatus(String status) {
        if (status == null) return;
        post(() -> statusView.setText(status));
    }

    public void setGameTitle(String gameName) {
        if (gameName == null || gameName.trim().isEmpty()) return;
        post(() -> gameTitleView.setText(gameName.trim()));
    }

    public void setDismissButtonVisible(boolean visible) {
        dismissButton.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    public void setOnDismissListener(Runnable onDismiss) {
        this.onDismiss = onDismiss;
    }

    public boolean isShowing() {
        return !dismissed && getVisibility() == View.VISIBLE;
    }

    public void start() {
        if (dismissed) return;
        running = true;
        setVisibility(View.VISIBLE);
        setAlpha(1f);
        updateElapsedText();
        handler.removeCallbacks(timerTick);
        handler.postDelayed(timerTick, TIMER_TICK_MS);
        progressBar.start();
    }

    public void hideAnimated() {
        post(() -> {
            if (dismissed) return;
            dismissed = true;
            running = false;
            handler.removeCallbacks(timerTick);
            progressBar.stop();
            animate()
                    .alpha(0f)
                    .setDuration(240L)
                    .withEndAction(() -> {
                        setVisibility(View.GONE);
                        if (onDismiss != null) onDismiss.run();
                    })
                    .start();
        });
    }

    public void dismiss() {
        if (dismissed) return;
        dismissed = true;
        running = false;
        handler.removeCallbacks(timerTick);
        progressBar.stop();
        animate().cancel();
        setVisibility(View.GONE);
        if (onDismiss != null) onDismiss.run();
    }

    private void updateElapsedText() {
        long elapsed = SystemClock.elapsedRealtime() - startElapsedRealtimeMs;
        elapsedView.setText(formatElapsed(elapsed));
    }

    @Override
    protected void onDetachedFromWindow() {
        running = false;
        handler.removeCallbacks(timerTick);
        progressBar.stop();
        super.onDetachedFromWindow();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        // Absorb touches while waiting overlay is visible so accidental taps don't hit background views.
        return isShowing() || super.onTouchEvent(event);
    }

    private static final class IndeterminateBarView extends View {
        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF trackRect = new RectF();
        private final RectF segRect = new RectF();
        private ValueAnimator animator;
        private float phase = 0f;

        IndeterminateBarView(Context context) {
            super(context);
            trackPaint.setColor(Color.parseColor("#1F2933"));
            barPaint.setColor(Color.parseColor("#0A84D6"));
        }

        void start() {
            if (animator != null && animator.isRunning()) return;
            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(1500L);
            animator.setRepeatCount(ValueAnimator.INFINITE);
            animator.setRepeatMode(ValueAnimator.RESTART);
            animator.setInterpolator(new LinearInterpolator());
            animator.addUpdateListener(a -> {
                phase = (float) a.getAnimatedValue();
                invalidate();
            });
            animator.start();
        }

        void stop() {
            if (animator != null) {
                animator.cancel();
                animator = null;
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            float radius = h * 0.5f;
            trackRect.set(0f, 0f, w, h);
            canvas.drawRoundRect(trackRect, radius, radius, trackPaint);

            float segW = w * 0.28f;
            float left = -segW + phase * (w + segW);
            float clampedLeft = Math.max(0f, left);
            float clampedRight = Math.min((float) w, left + segW);
            if (clampedRight > clampedLeft) {
                segRect.set(clampedLeft, 0f, clampedRight, h);
                canvas.drawRoundRect(segRect, radius, radius, barPaint);
            }
        }
    }
}
