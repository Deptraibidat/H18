package com.personal.pcruntime;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.winlator.widget.TouchpadView;
import com.winlator.winhandler.MouseEventFlags;
import com.winlator.winhandler.WinHandler;
import com.winlator.xserver.Pointer;
import com.winlator.xserver.XKeycode;
import com.winlator.xserver.XServer;

import java.util.HashMap;
import java.util.Map;

/**
 * Stage 4 Unity Controls Overlay:
 * - True simultaneous multi-touch (per-pointer tracking; unhandled touches pass through to TouchpadView).
 * - Combined "Xoay" button: tap (<200ms) = right-click; hold+drag = continuous camera rotation.
 * - Middle-click ("Giữa") and Left-click ("Trái") buttons.
 * - Live in-game layout editor: drag, resize, opacity, hide/show, preset switch, reset default.
 * - Relative vs Absolute mouse mode toggle with sensitivity adjustment.
 * - Never intercepts physical gamepad events.
 */
public class UnityControlsOverlay extends FrameLayout {
    private static final String PREFS_NAME = "unity_controls_layouts";
    private static final long ROTATE_TAP_MS = 200L;
    private static final float ROTATE_DRAG_THRESHOLD_PX = 12f;

    private final XServer xServer;
    private final TouchpadView touchpadView;
    private final SharedPreferences prefs;
    private final String profileKey;

    private ControlLayoutStore.LayoutConfig config;
    private final OverlayCanvasView canvasView;
    private final LinearLayout quickMenuBar;
    private final LinearLayout editBar;

    private boolean buttonsVisible = false;
    private boolean editMode = false;
    private ControlLayoutStore.ButtonSpec selectedButton = null;
    private Runnable onToggleAod;

    // Active pointer tracking for true simultaneous multi-touch
    private final Map<Integer, ControlLayoutStore.ButtonSpec> activePointers = new HashMap<>();
    private int rotatePointerId = -1;
    private int touchpadPointerId = -1;
    private long rotateDownMs = 0L;
    private float rotateStartX = 0f, rotateStartY = 0f;
    private float rotateLastX = 0f, rotateLastY = 0f;
    private boolean rotateIsDragging = false;
    private float editDragOffsetX = 0f, editDragOffsetY = 0f;

    public UnityControlsOverlay(Context context, XServer xServer, TouchpadView touchpadView, String profileId) {
        super(context);
        this.xServer = xServer;
        this.touchpadView = touchpadView;
        this.prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        this.profileKey = "layout_" + AutoContainerManager.sanitizeId(profileId);
        this.config = ControlLayoutStore.deserialize(prefs.getString(profileKey, null));

        setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        canvasView = new OverlayCanvasView(context);
        addView(canvasView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        // Floating corner toggle button (H18)
        TextView toggleBtn = makePillButton(context, "H18", Color.parseColor("#E00D1117"));
        toggleBtn.setTextSize(13f);
        toggleBtn.setTypeface(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD);
        toggleBtn.setPadding(24, 14, 24, 14);
        FrameLayout.LayoutParams toggleLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.END
        );
        toggleLp.topMargin = 18;
        toggleLp.rightMargin = 20;
        addView(toggleBtn, toggleLp);

        quickMenuBar = buildQuickMenuBar(context);
        FrameLayout.LayoutParams quickLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL
        );
        quickLp.topMargin = 16;
        quickMenuBar.setVisibility(View.GONE);
        addView(quickMenuBar, quickLp);

        editBar = buildEditBar(context);
        FrameLayout.LayoutParams editLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL
        );
        editLp.topMargin = 16;
        editBar.setVisibility(View.GONE);
        addView(editBar, editLp);

        toggleBtn.setOnClickListener(v -> {
            if (editMode) {
                exitEditMode(true);
            } else {
                quickMenuBar.setVisibility(quickMenuBar.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
            }
        });
        toggleBtn.setOnLongClickListener(v -> {
            buttonsVisible = true;
            enterEditMode();
            return true;
        });

        applyMouseConfig();
    }

    public void setOnToggleAod(Runnable onToggleAod) {
        this.onToggleAod = onToggleAod;
    }

    private LinearLayout buildQuickMenuBar(Context context) {
        LinearLayout bar = new LinearLayout(context);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setPadding(12, 8, 12, 8);
        bar.setBackground(roundBg(Color.parseColor("#E6141B24"), 24f));

        bar.addView(makeBarAction(context, "Nút ảo", v -> {
            buttonsVisible = !buttonsVisible;
            if (!buttonsVisible) releaseAllActiveInputs();
            canvasView.invalidate();
        }));
        bar.addView(makeBarAction(context, "Sắp xếp", v -> {
            buttonsVisible = true;
            enterEditMode();
        }));
        bar.addView(makeBarAction(context, mouseModeLabel(config.mouseMode), v -> {
            if (ControlLayoutStore.MOUSE_RELATIVE.equals(config.mouseMode)) {
                config.mouseMode = ControlLayoutStore.MOUSE_ABSOLUTE;
            } else if (ControlLayoutStore.MOUSE_ABSOLUTE.equals(config.mouseMode)) {
                config.mouseMode = ControlLayoutStore.MOUSE_RAW_3D;
            } else {
                config.mouseMode = ControlLayoutStore.MOUSE_RELATIVE;
            }
            applyMouseConfig();
            saveLayout();
            ((TextView) v).setText(mouseModeLabel(config.mouseMode));
        }));
        bar.addView(makeBarAction(context, "Nhạy-", v -> {
            config.sensitivity = Math.max(0.4f, config.sensitivity - 0.2f);
            applyMouseConfig();
            saveLayout();
        }));
        bar.addView(makeBarAction(context, "Nhạy+", v -> {
            config.sensitivity = Math.min(2.6f, config.sensitivity + 0.2f);
            applyMouseConfig();
            saveLayout();
        }));
        bar.addView(makeBarAction(context, "WASD", v -> {
            config = ControlLayoutStore.defaultUnityWasdPreset();
            buttonsVisible = true;
            applyMouseConfig();
            saveLayout();
            canvasView.invalidate();
        }));
        bar.addView(makeBarAction(context, "P&C", v -> {
            config = ControlLayoutStore.defaultPointClickPreset();
            buttonsVisible = true;
            applyMouseConfig();
            saveLayout();
            canvasView.invalidate();
        }));
        bar.addView(makeBarAction(context, "AOD", v -> {
            bar.setVisibility(View.GONE);
            if (onToggleAod != null) onToggleAod.run();
        }));
        return bar;
    }

    private LinearLayout buildEditBar(Context context) {
        LinearLayout bar = new LinearLayout(context);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setPadding(12, 8, 12, 8);
        bar.setBackground(roundBg(Color.parseColor("#EE1E293B"), 24f));

        bar.addView(makeBarAction(context, "Cỡ-", v -> {
            if (selectedButton != null) {
                selectedButton.scale = Math.max(0.6f, selectedButton.scale - 0.1f);
                canvasView.invalidate();
            }
        }));
        bar.addView(makeBarAction(context, "Cỡ+", v -> {
            if (selectedButton != null) {
                selectedButton.scale = Math.min(2.0f, selectedButton.scale + 0.1f);
                canvasView.invalidate();
            }
        }));
        bar.addView(makeBarAction(context, "Mờ-", v -> {
            config.opacity = Math.max(0.15f, config.opacity - 0.1f);
            canvasView.invalidate();
        }));
        bar.addView(makeBarAction(context, "Đậm+", v -> {
            config.opacity = Math.min(1.0f, config.opacity + 0.1f);
            canvasView.invalidate();
        }));
        bar.addView(makeBarAction(context, "Ẩn/Hiện", v -> {
            if (selectedButton != null) {
                selectedButton.visible = !selectedButton.visible;
                canvasView.invalidate();
            }
        }));
        bar.addView(makeBarAction(context, "Mặc định", v -> {
            config = ControlLayoutStore.defaultUnityWasdPreset();
            selectedButton = null;
            canvasView.invalidate();
        }));
        bar.addView(makeBarAction(context, "Xong", v -> exitEditMode(true)));
        return bar;
    }

    private void enterEditMode() {
        releaseAllActiveInputs();
        editMode = true;
        quickMenuBar.setVisibility(View.GONE);
        editBar.setVisibility(View.VISIBLE);
        canvasView.invalidate();
    }

    private void exitEditMode(boolean save) {
        editMode = false;
        selectedButton = null;
        editBar.setVisibility(View.GONE);
        if (save) saveLayout();
        canvasView.invalidate();
    }

    private static String mouseModeLabel(String mode) {
        if (ControlLayoutStore.MOUSE_ABSOLUTE.equals(mode)) return "Chạm trực tiếp";
        if (ControlLayoutStore.MOUSE_RAW_3D.equals(mode)) return "3D Raw";
        return "Touchpad";
    }

    private void applyMouseConfig() {
        boolean absolute = ControlLayoutStore.MOUSE_ABSOLUTE.equals(config.mouseMode);
        boolean raw3d = ControlLayoutStore.MOUSE_RAW_3D.equals(config.mouseMode);
        // Only enable WinHandler raw relative deltas when user explicitly selects 3D Raw mode;
        // otherwise keep X11 pointer injection active so touch/cursor always responds in Unity menus & games.
        if (xServer != null) xServer.setRelativeMouseMovement(raw3d);
        if (touchpadView != null) {
            touchpadView.setSimTouchScreen(absolute);
            touchpadView.setSensitivity(config.sensitivity);
        }
    }

    private void saveLayout() {
        prefs.edit().putString(profileKey, ControlLayoutStore.serialize(config)).apply();
    }

    private void releaseAllActiveInputs() {
        for (ControlLayoutStore.ButtonSpec b : activePointers.values()) {
            releaseButton(b, false);
        }
        activePointers.clear();
        rotatePointerId = -1;
        rotateIsDragging = false;
        if (touchpadPointerId != -1 && touchpadView != null) {
            touchpadView.mouseMove(0f, 0f, MotionEvent.ACTION_UP);
        }
        touchpadPointerId = -1;
        canvasView.invalidate();
    }

    private void pressButton(ControlLayoutStore.ButtonSpec b) {
        if (xServer == null) return;
        switch (b.actionType) {
            case ControlLayoutStore.ACTION_KEY:
                try {
                    xServer.injectKeyPress(XKeycode.valueOf(b.actionValue));
                } catch (IllegalArgumentException ignored) {}
                break;
            case ControlLayoutStore.ACTION_MOUSE_LEFT:
                xServer.injectPointerButtonPress(Pointer.Button.BUTTON_LEFT);
                break;
            case ControlLayoutStore.ACTION_MOUSE_MIDDLE:
                xServer.injectPointerButtonPress(Pointer.Button.BUTTON_MIDDLE);
                break;
            case ControlLayoutStore.ACTION_ROTATE_RIGHT:
                // Deferred until either drag threshold is crossed or short tap completes.
                break;
        }
    }

    private void releaseButton(ControlLayoutStore.ButtonSpec b, boolean wasTap) {
        if (xServer == null) return;
        switch (b.actionType) {
            case ControlLayoutStore.ACTION_KEY:
                try {
                    xServer.injectKeyRelease(XKeycode.valueOf(b.actionValue));
                } catch (IllegalArgumentException ignored) {}
                break;
            case ControlLayoutStore.ACTION_MOUSE_LEFT:
                xServer.injectPointerButtonRelease(Pointer.Button.BUTTON_LEFT);
                break;
            case ControlLayoutStore.ACTION_MOUSE_MIDDLE:
                xServer.injectPointerButtonRelease(Pointer.Button.BUTTON_MIDDLE);
                break;
            case ControlLayoutStore.ACTION_ROTATE_RIGHT:
                if (rotateIsDragging) {
                    xServer.injectPointerButtonRelease(Pointer.Button.BUTTON_RIGHT);
                } else if (wasTap) {
                    xServer.injectPointerButtonPress(Pointer.Button.BUTTON_RIGHT);
                    xServer.injectPointerButtonRelease(Pointer.Button.BUTTON_RIGHT);
                }
                break;
        }
    }

    private void sendRotateDelta(float dx, float dy) {
        if (xServer == null) return;
        int ix = Math.round(dx * config.sensitivity);
        int iy = Math.round(dy * config.sensitivity);
        if (ix == 0 && iy == 0) return;
        if (ControlLayoutStore.MOUSE_RAW_3D.equals(config.mouseMode)) {
            WinHandler wh = xServer.getWinHandler();
            if (wh != null) {
                wh.mouseEvent(MouseEventFlags.MOVE, ix, iy, 0);
                return;
            }
        }
        xServer.injectPointerMoveDelta(ix, iy);
    }

    private class OverlayCanvasView extends View {
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF tmpRect = new RectF();

        OverlayCanvasView(Context context) {
            super(context);
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeWidth(3f);
            textPaint.setColor(Color.WHITE);
            textPaint.setTextAlign(Paint.Align.CENTER);
        }

        private float baseRadiusPx() {
            float dm = getResources().getDisplayMetrics().density;
            return 28f * dm;
        }

        private void computeRect(ControlLayoutStore.ButtonSpec b, RectF out) {
            float cx = b.normX * getWidth();
            float cy = b.normY * getHeight();
            float r = baseRadiusPx() * b.scale;
            out.set(cx - r, cy - r, cx + r, cy + r);
        }

        private ControlLayoutStore.ButtonSpec hitTest(float x, float y, boolean includeHidden) {
            for (int i = config.buttons.size() - 1; i >= 0; i--) {
                ControlLayoutStore.ButtonSpec b = config.buttons.get(i);
                if (!includeHidden && !b.visible) continue;
                computeRect(b, tmpRect);
                if (tmpRect.contains(x, y)) return b;
            }
            return null;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (!buttonsVisible && !editMode) return;
            if (getWidth() == 0 || getHeight() == 0) return;

            if (editMode) {
                canvas.drawColor(Color.argb(65, 10, 15, 22));
            }

            int alpha = Math.round(config.opacity * 255f);
            for (ControlLayoutStore.ButtonSpec b : config.buttons) {
                if (!b.visible && !editMode) continue;
                computeRect(b, tmpRect);
                boolean pressed = activePointers.containsValue(b);
                boolean isSelected = editMode && b == selectedButton;

                int drawAlpha = !b.visible ? 55 : (pressed ? Math.min(255, alpha + 85) : alpha);
                int baseColor = ControlLayoutStore.ACTION_ROTATE_RIGHT.equals(b.actionType)
                        ? Color.rgb(14, 116, 144)
                        : (ControlLayoutStore.ACTION_MOUSE_MIDDLE.equals(b.actionType) || ControlLayoutStore.ACTION_MOUSE_LEFT.equals(b.actionType))
                        ? Color.rgb(16, 122, 92)
                        : Color.rgb(30, 41, 59);

                fillPaint.setColor(Color.argb(drawAlpha, Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor)));
                canvas.drawRoundRect(tmpRect, tmpRect.width() * 0.28f, tmpRect.height() * 0.28f, fillPaint);

                strokePaint.setColor(isSelected ? Color.rgb(251, 191, 36) : Color.argb(drawAlpha, 226, 232, 240));
                canvas.drawRoundRect(tmpRect, tmpRect.width() * 0.28f, tmpRect.height() * 0.28f, strokePaint);

                textPaint.setAlpha(Math.max(90, drawAlpha));
                textPaint.setTextSize(Math.max(18f, tmpRect.height() * 0.26f));
                Paint.FontMetrics fm = textPaint.getFontMetrics();
                float textY = tmpRect.centerY() - (fm.ascent + fm.descent) * 0.5f;
                canvas.drawText(b.label, tmpRect.centerX(), textY, textPaint);
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (!buttonsVisible && !editMode) return false;

            if (editMode) {
                float x = event.getX();
                float y = event.getY();
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        selectedButton = hitTest(x, y, true);
                        if (selectedButton != null) {
                            editDragOffsetX = x - selectedButton.normX * getWidth();
                            editDragOffsetY = y - selectedButton.normY * getHeight();
                            invalidate();
                            return true;
                        }
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (selectedButton != null && getWidth() > 0 && getHeight() > 0) {
                            selectedButton.normX = Math.max(0.03f, Math.min(0.97f, (x - editDragOffsetX) / getWidth()));
                            selectedButton.normY = Math.max(0.06f, Math.min(0.94f, (y - editDragOffsetY) / getHeight()));
                            invalidate();
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        return true;
                }
                return true;
            }

            // Play mode: claim ONLY pointers that hit a visible button.
            // Unclaimed touches pass directly through to TouchpadView below.
            int action = event.getActionMasked();
            int idx = event.getActionIndex();
            int pid = event.getPointerId(idx);

            switch (action) {
                case MotionEvent.ACTION_DOWN:
                case MotionEvent.ACTION_POINTER_DOWN: {
                    float x = event.getX(idx);
                    float y = event.getY(idx);
                    ControlLayoutStore.ButtonSpec hit = hitTest(x, y, false);
                    if (hit != null) {
                        activePointers.put(pid, hit);
                        if (ControlLayoutStore.ACTION_ROTATE_RIGHT.equals(hit.actionType)) {
                            rotatePointerId = pid;
                            rotateDownMs = SystemClock.uptimeMillis();
                            rotateStartX = rotateLastX = x;
                            rotateStartY = rotateLastY = y;
                            rotateIsDragging = false;
                        } else {
                            pressButton(hit);
                        }
                        invalidate();
                        return true;
                    }
                    // When a button is already held, Android keeps sending secondary pointer events here:
                    // forward the unclaimed finger directly to TouchpadView for true simultaneous multi-touch.
                    if (action == MotionEvent.ACTION_POINTER_DOWN && touchpadPointerId == -1 && touchpadView != null) {
                        touchpadPointerId = pid;
                        touchpadView.mouseMove(x, y, MotionEvent.ACTION_DOWN);
                        return true;
                    }
                    return false;
                }
                case MotionEvent.ACTION_MOVE: {
                    boolean handledRotate = false;
                    boolean handledTouchpad = false;
                    if (rotatePointerId != -1) {
                        int rIdx = event.findPointerIndex(rotatePointerId);
                        if (rIdx >= 0) {
                            float rx = event.getX(rIdx);
                            float ry = event.getY(rIdx);
                            if (!rotateIsDragging && Math.hypot(rx - rotateStartX, ry - rotateStartY) > ROTATE_DRAG_THRESHOLD_PX) {
                                rotateIsDragging = true;
                                if (xServer != null) xServer.injectPointerButtonPress(Pointer.Button.BUTTON_RIGHT);
                            }
                            if (rotateIsDragging) {
                                sendRotateDelta(rx - rotateLastX, ry - rotateLastY);
                            }
                            rotateLastX = rx;
                            rotateLastY = ry;
                            handledRotate = true;
                        }
                    }
                    if (touchpadPointerId != -1 && touchpadView != null) {
                        int tIdx = event.findPointerIndex(touchpadPointerId);
                        if (tIdx >= 0) {
                            touchpadView.mouseMove(event.getX(tIdx), event.getY(tIdx), MotionEvent.ACTION_MOVE);
                            handledTouchpad = true;
                        } else {
                            touchpadView.mouseMove(0f, 0f, MotionEvent.ACTION_UP);
                            touchpadPointerId = -1;
                        }
                    }
                    return handledRotate || handledTouchpad || !activePointers.isEmpty();
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_POINTER_UP:
                case MotionEvent.ACTION_CANCEL: {
                    if (action == MotionEvent.ACTION_CANCEL) {
                        releaseAllActiveInputs();
                        return true;
                    }
                    if (pid == touchpadPointerId) {
                        if (touchpadView != null) {
                            touchpadView.mouseMove(event.getX(idx), event.getY(idx), MotionEvent.ACTION_UP);
                        }
                        touchpadPointerId = -1;
                        return true;
                    }
                    ControlLayoutStore.ButtonSpec b = activePointers.remove(pid);
                    if (b != null) {
                        boolean wasTap = false;
                        if (pid == rotatePointerId) {
                            wasTap = !rotateIsDragging && (SystemClock.uptimeMillis() - rotateDownMs) < ROTATE_TAP_MS;
                            releaseButton(b, wasTap);
                            rotatePointerId = -1;
                            rotateIsDragging = false;
                        } else {
                            releaseButton(b, false);
                        }
                        invalidate();
                        return true;
                    }
                    if (action == MotionEvent.ACTION_UP && touchpadPointerId != -1) {
                        if (touchpadView != null) touchpadView.mouseMove(0f, 0f, MotionEvent.ACTION_UP);
                        touchpadPointerId = -1;
                    }
                    return false;
                }
            }
            return false;
        }
    }

    private static TextView makePillButton(Context context, String label, int bgColor) {
        TextView tv = new TextView(context);
        tv.setText(label);
        tv.setTextColor(Color.WHITE);
        tv.setGravity(Gravity.CENTER);
        tv.setBackground(roundBg(bgColor, 40f));
        return tv;
    }

    private static Button makeBarAction(Context context, String label, OnClickListener onClick) {
        Button btn = new Button(context);
        btn.setText(label);
        btn.setAllCaps(false);
        btn.setTextColor(Color.WHITE);
        btn.setTextSize(11.5f);
        btn.setPadding(16, 4, 16, 4);
        btn.setBackground(roundBg(Color.parseColor("#FF334155"), 16f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.leftMargin = 6;
        lp.rightMargin = 6;
        btn.setLayoutParams(lp);
        btn.setOnClickListener(onClick);
        return btn;
    }

    private static GradientDrawable roundBg(int color, float radiusPx) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radiusPx);
        return d;
    }
}
