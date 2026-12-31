package com.personal.pcruntime;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Pure-black OLED Always-On Display overlay for H18 PC Runtime.
 * Keeps the game alive & screen awake at minimal brightness while shifting pixels
 * every 15 seconds to reduce OLED burn-in. Double-tap anywhere to resume.
 */
public class AodOverlayView extends FrameLayout {
    private static final long TICK_INTERVAL_MS = 15000L;
    private static final long DOUBLE_TAP_WINDOW_MS = 400L;
    private static final int[][] SHIFT_OFFSETS_DP = {
            {0, 0}, {16, -12}, {-18, 10}, {12, 18}, {-14, -16}, {20, 4}, {-10, 20}
    };

    private final LinearLayout centerContainer;
    private final TextView clockView;
    private final TextView dateBadgeView;
    private final TextView gameTitleView;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final SimpleDateFormat clockFmt = new SimpleDateFormat("HH:mm", Locale.getDefault());
    private final SimpleDateFormat dateFmt = new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault());

    private Activity hostActivity;
    private float savedBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
    private long lastTapMs = 0L;
    private int shiftIndex = 0;

    private final Runnable tickRunnable = new Runnable() {
        @Override
        public void run() {
            if (!isActive()) return;
            updateClock();
            applyBurnInShift();
            handler.postDelayed(this, TICK_INTERVAL_MS);
        }
    };

    public AodOverlayView(Context context, String gameTitle) {
        super(context);
        setBackgroundColor(Color.BLACK);
        setClickable(true);
        setFocusable(true);
        setVisibility(View.GONE);
        setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        centerContainer = new LinearLayout(context);
        centerContainer.setOrientation(LinearLayout.VERTICAL);
        centerContainer.setGravity(Gravity.CENTER_HORIZONTAL);
        centerContainer.setPadding(48, 32, 48, 32);

        clockView = new TextView(context);
        clockView.setTextSize(42f);
        clockView.setTextColor(Color.parseColor("#9AA5B1"));
        clockView.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        clockView.setGravity(Gravity.CENTER);
        centerContainer.addView(clockView);

        dateBadgeView = new TextView(context);
        dateBadgeView.setTextSize(12f);
        dateBadgeView.setTextColor(Color.parseColor("#4DB8FF"));
        dateBadgeView.setTypeface(Typeface.MONOSPACE);
        dateBadgeView.setGravity(Gravity.CENTER);
        dateBadgeView.setPadding(0, 6, 0, 20);
        centerContainer.addView(dateBadgeView);

        gameTitleView = new TextView(context);
        gameTitleView.setText(gameTitle != null && !gameTitle.trim().isEmpty() ? gameTitle : "H18 PC Runtime");
        gameTitleView.setTextSize(15f);
        gameTitleView.setTextColor(Color.parseColor("#C9D1D9"));
        gameTitleView.setGravity(Gravity.CENTER);
        centerContainer.addView(gameTitleView);

        TextView hintView = new TextView(context);
        hintView.setText("Game đang chạy · Chạm 2 lần để mở lại");
        hintView.setTextSize(12f);
        hintView.setTextColor(Color.parseColor("#6E7681"));
        hintView.setGravity(Gravity.CENTER);
        hintView.setPadding(0, 14, 0, 0);
        centerContainer.addView(hintView);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
        );
        addView(centerContainer, lp);
        updateClock();
    }

    public void setGameTitle(String gameTitle) {
        if (gameTitle != null && !gameTitle.trim().isEmpty()) {
            gameTitleView.setText(gameTitle);
        }
    }

    public boolean isActive() {
        return getVisibility() == View.VISIBLE;
    }

    public void enable(Activity activity) {
        if (activity == null) return;
        hostActivity = activity;
        if (isActive()) return;

        Window window = activity.getWindow();
        if (window != null) {
            WindowManager.LayoutParams attrs = window.getAttributes();
            savedBrightness = attrs.screenBrightness;
            attrs.screenBrightness = 0.01f;
            window.setAttributes(attrs);
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }

        lastTapMs = 0L;
        setVisibility(View.VISIBLE);
        bringToFront();
        updateClock();
        handler.removeCallbacks(tickRunnable);
        handler.postDelayed(tickRunnable, TICK_INTERVAL_MS);
    }

    public void disable(Activity activity) {
        handler.removeCallbacks(tickRunnable);
        setVisibility(View.GONE);
        centerContainer.setTranslationX(0f);
        centerContainer.setTranslationY(0f);

        Activity target = activity != null ? activity : hostActivity;
        if (target != null && target.getWindow() != null) {
            WindowManager.LayoutParams attrs = target.getWindow().getAttributes();
            attrs.screenBrightness = savedBrightness;
            target.getWindow().setAttributes(attrs);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!isActive()) return false;
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            long now = SystemClock.uptimeMillis();
            if (now - lastTapMs <= DOUBLE_TAP_WINDOW_MS) {
                lastTapMs = 0L;
                disable(hostActivity);
            } else {
                lastTapMs = now;
            }
        }
        // Swallow all touch events while AOD is active so game is not accidentally tapped.
        return true;
    }

    private void updateClock() {
        Date now = new Date();
        clockView.setText(clockFmt.format(now));
        dateBadgeView.setText(dateFmt.format(now) + " · H18 AOD");
    }

    private void applyBurnInShift() {
        float density = getResources().getDisplayMetrics().density;
        shiftIndex = (shiftIndex + 1) % SHIFT_OFFSETS_DP.length;
        int[] offset = SHIFT_OFFSETS_DP[shiftIndex];
        centerContainer.animate()
                .translationX(offset[0] * density)
                .translationY(offset[1] * density)
                .setDuration(400)
                .start();
    }

    @Override
    protected void onDetachedFromWindow() {
        handler.removeCallbacks(tickRunnable);
        super.onDetachedFromWindow();
    }
}
