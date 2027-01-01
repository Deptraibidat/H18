package com.personal.pcruntime;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import com.winlator.core.AppUtils;
import com.winlator.inputcontrols.ExternalController;
import com.winlator.inputcontrols.GamepadSlot;
import com.winlator.inputcontrols.GamepadState;
import com.winlator.inputcontrols.GamepadVibration;
import com.winlator.widget.TouchpadView;
import com.winlator.winhandler.GamepadHandler;
import com.winlator.winhandler.MouseEventFlags;
import com.winlator.winhandler.WinHandler;
import com.winlator.xserver.Pointer;
import com.winlator.xserver.XKeycode;
import com.winlator.xserver.XServer;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * H18 Deep Custom Controls Overlay:
 * - True simultaneous multi-touch for buttons, 360° analog joysticks, 4-way D-Pads, and Touchpad.
 * - Full keyboard picker, mouse actions (Left/Right/Middle/Scroll/Rotate-Camera), virtual Xbox/XInput
 *   gamepad buttons & analog sticks (wired to real GamepadHandler), and toggle-hold buttons.
 * - Live in-game editor: Add, Edit (label, binding, shape, color, toggle, size), Duplicate,
 *   Delete, Drag with alignment grid, Opacity, Visibility, and Presets.
 */
public class UnityControlsOverlay extends FrameLayout {
    private static final String PREFS_NAME = "unity_controls_layouts";
    private static final long ROTATE_TAP_MS = 200L;
    private static final float ROTATE_DRAG_THRESHOLD_PX = 12f;
    private static final long EDIT_DOUBLE_TAP_MS = 320L;
    private static final float STICK_KEY_DEADZONE = 0.25f;
    private static final float STICK_GAMEPAD_DEADZONE = 0.12f;
    private static final float DPAD_THRESHOLD = 0.22f;
    private static final long MOUSE_STICK_TICK_MS = 16L;

    // H18 Dark Flat palette
    private static final int COL_BG = Color.parseColor("#0D1117");
    private static final int COL_SURFACE = Color.parseColor("#161B22");
    private static final int COL_BORDER = Color.parseColor("#1F2933");
    private static final int COL_ACCENT = Color.parseColor("#0A84D6");
    private static final int COL_ACCENT_LIGHT = Color.parseColor("#4DB8FF");
    private static final int COL_TEXT = Color.parseColor("#F2F5F7");
    private static final int COL_TEXT_SUB = Color.parseColor("#9AA5B1");
    private static final int COL_ERROR = Color.parseColor("#EF4444");

    private static final String[] COLOR_SWATCHES = {
            "", "#0A84D6", "#107A5C", "#D97706", "#DC2626", "#7C3AED", "#334155"
    };

    private static final class PickerItem {
        final String label;
        final String desc;
        final String actionType;
        final String actionValue;
        final String shape;

        PickerItem(String label, String desc, String actionType, String actionValue, String shape) {
            this.label = label;
            this.desc = desc;
            this.actionType = actionType;
            this.actionValue = actionValue;
            this.shape = shape;
        }
    }

    private interface PickerCallback {
        void onPicked(PickerItem item);
    }

    private static final class ActiveStickState {
        final ControlLayoutStore.ButtonSpec spec;
        float normDx = 0f;
        float normDy = 0f;
        boolean up, down, left, right;

        ActiveStickState(ControlLayoutStore.ButtonSpec spec) {
            this.spec = spec;
        }
    }

    private final class H18VirtualGamepadSlot implements GamepadSlot {
        private final GamepadState state = new GamepadState();
        private final GamepadVibration vibration;

        H18VirtualGamepadSlot(Context context) {
            GamepadVibration vib = null;
            try {
                vib = new GamepadVibration(context);
            } catch (Throwable ignored) {}
            this.vibration = vib;
        }

        @Override
        public String getName() {
            return "H18 Virtual Gamepad";
        }

        @Override
        public short getVendorId() {
            return 0x045E; // Xbox 360 Controller
        }

        @Override
        public short getProductId() {
            return 0x028E;
        }

        @Override
        public GamepadState getGamepadState() {
            return state;
        }

        @Override
        public GamepadVibration getGamepadVibration() {
            return vibration;
        }
    }

    private final XServer xServer;
    private final TouchpadView touchpadView;
    private final SharedPreferences prefs;
    private final String profileKey;
    private final H18VirtualGamepadSlot virtualGamepad;

    private ControlLayoutStore.LayoutConfig config;
    private final OverlayCanvasView canvasView;
    private final HorizontalScrollView quickMenuScroll;
    private final HorizontalScrollView editBarScroll;
    private final TextView editHintView;
    private final TextView mouseModeBtn;

    private boolean buttonsVisible = false;
    private boolean editMode = false;
    private ControlLayoutStore.ButtonSpec selectedButton = null;

    // Active pointer tracking for true simultaneous multi-touch
    private final Map<Integer, ControlLayoutStore.ButtonSpec> activePointers = new HashMap<>();
    private final Map<Integer, ActiveStickState> activeSticks = new HashMap<>();
    private final Set<String> toggledButtonIds = new HashSet<>();
    private int rotatePointerId = -1;
    private int touchpadPointerId = -1;
    private long rotateDownMs = 0L;
    private float rotateStartX = 0f, rotateStartY = 0f;
    private float rotateLastX = 0f, rotateLastY = 0f;
    private boolean rotateIsDragging = false;
    private float editDragOffsetX = 0f, editDragOffsetY = 0f;
    private long lastEditTapMs = 0L;
    private ControlLayoutStore.ButtonSpec lastEditTapButton = null;

    // Continuous ticker for JOYSTICK -> MOUSE mode
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean mouseStickLoopRunning = false;
    private final Runnable mouseStickRunnable = new Runnable() {
        @Override
        public void run() {
            boolean anyMouseStick = false;
            for (ActiveStickState st : activeSticks.values()) {
                if (ControlLayoutStore.ACTION_JOYSTICK.equals(st.spec.actionType)
                        && ControlLayoutStore.STICK_MOUSE.equals(st.spec.actionValue)) {
                    anyMouseStick = true;
                    float mag = (float) Math.hypot(st.normDx, st.normDy);
                    if (mag > STICK_GAMEPAD_DEADZONE) {
                        sendRotateDelta(st.normDx * 14f, st.normDy * 14f);
                    }
                }
            }
            if (anyMouseStick) {
                handler.postDelayed(this, MOUSE_STICK_TICK_MS);
            } else {
                mouseStickLoopRunning = false;
            }
        }
    };

    public UnityControlsOverlay(Context context, XServer xServer, TouchpadView touchpadView, String profileId) {
        super(context);
        this.xServer = xServer;
        this.touchpadView = touchpadView;
        this.prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        this.profileKey = "layout_" + AutoContainerManager.sanitizeId(profileId);
        this.config = ControlLayoutStore.deserialize(prefs.getString(profileKey, null));
        this.virtualGamepad = new H18VirtualGamepadSlot(context);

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
        float dp = getResources().getDisplayMetrics().density;
        TextView toggleBtn = makePillButton(context, "H18", Color.parseColor("#E00D1117"));
        toggleBtn.setTextSize(13f);
        toggleBtn.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        toggleBtn.setPadding((int) (14 * dp), (int) (7 * dp), (int) (14 * dp), (int) (7 * dp));
        FrameLayout.LayoutParams toggleLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.END
        );
        toggleLp.topMargin = (int) (10 * dp);
        toggleLp.rightMargin = (int) (12 * dp);
        addView(toggleBtn, toggleLp);

        // Quick menu bar (scrollable)
        quickMenuScroll = new HorizontalScrollView(context);
        quickMenuScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout quickBar = buildQuickMenuBar(context);
        mouseModeBtn = (TextView) quickBar.getChildAt(2);
        quickMenuScroll.addView(quickBar);
        FrameLayout.LayoutParams quickLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL
        );
        quickLp.topMargin = (int) (10 * dp);
        quickLp.leftMargin = (int) (12 * dp);
        quickLp.rightMargin = (int) (76 * dp);
        quickMenuScroll.setVisibility(View.GONE);
        addView(quickMenuScroll, quickLp);

        // Edit mode top bar (scrollable)
        editBarScroll = new HorizontalScrollView(context);
        editBarScroll.setHorizontalScrollBarEnabled(false);
        editBarScroll.addView(buildEditBar(context));
        FrameLayout.LayoutParams editLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL
        );
        editLp.topMargin = (int) (10 * dp);
        editLp.leftMargin = (int) (12 * dp);
        editLp.rightMargin = (int) (76 * dp);
        editBarScroll.setVisibility(View.GONE);
        addView(editBarScroll, editLp);

        // Bottom hint bar in edit mode
        editHintView = new TextView(context);
        editHintView.setTextColor(COL_TEXT);
        editHintView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        editHintView.setGravity(Gravity.CENTER);
        editHintView.setPadding((int) (14 * dp), (int) (6 * dp), (int) (14 * dp), (int) (6 * dp));
        editHintView.setBackground(roundBgWithStroke(Color.parseColor("#E60D1117"), COL_BORDER, 999f));
        FrameLayout.LayoutParams hintLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL
        );
        hintLp.bottomMargin = (int) (12 * dp);
        editHintView.setVisibility(View.GONE);
        addView(editHintView, hintLp);

        toggleBtn.setOnClickListener(v -> {
            if (editMode) {
                exitEditMode(true);
            } else {
                quickMenuScroll.setVisibility(quickMenuScroll.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
            }
        });
        toggleBtn.setOnLongClickListener(v -> {
            buttonsVisible = true;
            enterEditMode();
            return true;
        });

        applyMouseConfig();
        syncVirtualGamepadRegistration();
    }

    private LinearLayout buildQuickMenuBar(Context context) {
        LinearLayout bar = new LinearLayout(context);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setPadding(10, 6, 10, 6);
        bar.setBackground(roundBgWithStroke(Color.parseColor("#EE0D1117"), COL_BORDER, 24f));

        bar.addView(makeBarAction(context, "Nút ảo", COL_SURFACE, v -> {
            buttonsVisible = !buttonsVisible;
            if (!buttonsVisible) releaseAllActiveInputs();
            syncVirtualGamepadRegistration();
            canvasView.invalidate();
        }));
        bar.addView(makeBarAction(context, "Tùy chỉnh", COL_ACCENT, v -> {
            buttonsVisible = true;
            enterEditMode();
        }));
        bar.addView(makeBarAction(context, mouseModeLabel(config.mouseMode), COL_SURFACE, v -> {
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
        bar.addView(makeBarAction(context, "Nhạy-", COL_SURFACE, v -> {
            config.sensitivity = Math.max(0.4f, config.sensitivity - 0.2f);
            applyMouseConfig();
            saveLayout();
        }));
        bar.addView(makeBarAction(context, "Nhạy+", COL_SURFACE, v -> {
            config.sensitivity = Math.min(2.6f, config.sensitivity + 0.2f);
            applyMouseConfig();
            saveLayout();
        }));
        bar.addView(makeBarAction(context, "Mẫu nút", COL_SURFACE, v -> showPresetDialog()));
        return bar;
    }

    private LinearLayout buildEditBar(Context context) {
        LinearLayout bar = new LinearLayout(context);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setPadding(10, 6, 10, 6);
        bar.setBackground(roundBgWithStroke(Color.parseColor("#F00D1117"), COL_ACCENT, 24f));

        bar.addView(makeBarAction(context, "+ Thêm", COL_ACCENT, v -> showAddControlDialog()));
        bar.addView(makeBarAction(context, "Sửa phím", COL_SURFACE, v -> {
            if (selectedButton != null) {
                showEditControlDialog(selectedButton);
            } else {
                updateEditHint("Chạm chọn 1 nút để sửa hoặc bấm + Thêm");
            }
        }));
        bar.addView(makeBarAction(context, "Xóa", Color.parseColor("#7F1D1D"), v -> {
            if (selectedButton != null) {
                config.buttons.remove(selectedButton);
                toggledButtonIds.remove(selectedButton.id);
                selectedButton = null;
                updateEditHint("Đã xóa nút");
                canvasView.invalidate();
            } else {
                updateEditHint("Chạm chọn 1 nút cần xóa");
            }
        }));
        bar.addView(makeBarAction(context, "Cỡ-", COL_SURFACE, v -> {
            if (selectedButton != null) {
                selectedButton.scale = Math.max(ControlLayoutStore.MIN_SCALE, selectedButton.scale - 0.1f);
                updateEditHint(selectedButton);
                canvasView.invalidate();
            }
        }));
        bar.addView(makeBarAction(context, "Cỡ+", COL_SURFACE, v -> {
            if (selectedButton != null) {
                selectedButton.scale = Math.min(ControlLayoutStore.MAX_SCALE, selectedButton.scale + 0.1f);
                updateEditHint(selectedButton);
                canvasView.invalidate();
            }
        }));
        bar.addView(makeBarAction(context, "Mờ-", COL_SURFACE, v -> {
            config.opacity = Math.max(0.15f, config.opacity - 0.1f);
            updateEditHint(String.format("Độ đậm: %d%%", Math.round(config.opacity * 100f)));
            canvasView.invalidate();
        }));
        bar.addView(makeBarAction(context, "Đậm+", COL_SURFACE, v -> {
            config.opacity = Math.min(1.0f, config.opacity + 0.1f);
            updateEditHint(String.format("Độ đậm: %d%%", Math.round(config.opacity * 100f)));
            canvasView.invalidate();
        }));
        bar.addView(makeBarAction(context, "Ẩn/Hiện", COL_SURFACE, v -> {
            if (selectedButton != null) {
                selectedButton.visible = !selectedButton.visible;
                updateEditHint(selectedButton);
                canvasView.invalidate();
            }
        }));
        bar.addView(makeBarAction(context, "Mẫu", COL_SURFACE, v -> showPresetDialog()));
        bar.addView(makeBarAction(context, "Xong", Color.parseColor("#107A5C"), v -> exitEditMode(true)));
        return bar;
    }

    private void enterEditMode() {
        releaseAllActiveInputs();
        editMode = true;
        quickMenuScroll.setVisibility(View.GONE);
        editBarScroll.setVisibility(View.VISIBLE);
        editHintView.setVisibility(View.VISIBLE);
        updateEditHint(selectedButton != null
                ? null
                : "Kéo để di chuyển · Chạm 2 lần để sửa · Bấm + Thêm để tạo nút/joystick/tay cầm");
        if (selectedButton != null) updateEditHint(selectedButton);
        canvasView.invalidate();
    }

    private void exitEditMode(boolean save) {
        editMode = false;
        selectedButton = null;
        editBarScroll.setVisibility(View.GONE);
        editHintView.setVisibility(View.GONE);
        if (save) saveLayout();
        syncVirtualGamepadRegistration();
        restoreImmersiveUi();
        canvasView.invalidate();
    }

    private void updateEditHint(ControlLayoutStore.ButtonSpec b) {
        if (b == null) return;
        String vis = b.visible ? "" : " [Đang ẩn]";
        updateEditHint("Đang chọn: " + b.label + " (" + ControlLayoutStore.describeAction(b.actionType, b.actionValue)
                + ")" + vis + " · Cỡ " + Math.round(b.scale * 100f) + "% · Chạm 2 lần để sửa");
    }

    private void updateEditHint(String text) {
        if (text != null) editHintView.setText(text);
    }

    private static String mouseModeLabel(String mode) {
        if (ControlLayoutStore.MOUSE_ABSOLUTE.equals(mode)) return "Chạm trực tiếp";
        if (ControlLayoutStore.MOUSE_RAW_3D.equals(mode)) return "3D Raw";
        return "Touchpad";
    }

    private void applyMouseConfig() {
        boolean absolute = ControlLayoutStore.MOUSE_ABSOLUTE.equals(config.mouseMode);
        boolean raw3d = ControlLayoutStore.MOUSE_RAW_3D.equals(config.mouseMode);
        if (xServer != null) xServer.setRelativeMouseMovement(raw3d);
        if (touchpadView != null) {
            touchpadView.setSimTouchScreen(absolute);
            touchpadView.setSensitivity(config.sensitivity);
        }
        if (mouseModeBtn != null) mouseModeBtn.setText(mouseModeLabel(config.mouseMode));
    }

    private void saveLayout() {
        prefs.edit().putString(profileKey, ControlLayoutStore.serialize(config)).apply();
    }

    private void syncVirtualGamepadRegistration() {
        if (xServer == null || xServer.getWinHandler() == null) return;
        GamepadHandler gh = xServer.getWinHandler().gamepadHandler;
        if (buttonsVisible && ControlLayoutStore.hasGamepadControls(config)) {
            gh.setCustomVirtualGamepad(virtualGamepad);
        } else {
            resetVirtualGamepadState();
            gh.setCustomVirtualGamepad(null);
        }
    }

    private void resetVirtualGamepadState() {
        GamepadState s = virtualGamepad.getGamepadState();
        s.thumbLX = 0f;
        s.thumbLY = 0f;
        s.thumbRX = 0f;
        s.thumbRY = 0f;
        s.triggerL = 0f;
        s.triggerR = 0f;
        s.buttons = 0;
        for (int i = 0; i < 4; i++) s.dpad[i] = false;
        sendVirtualGamepadState();
    }

    private void sendVirtualGamepadState() {
        if (xServer != null && xServer.getWinHandler() != null) {
            xServer.getWinHandler().gamepadHandler.sendGamepadState(virtualGamepad);
        }
    }

    private void restoreImmersiveUi() {
        if (getContext() instanceof Activity) {
            AppUtils.hideSystemUI((Activity) getContext());
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        releaseAllActiveInputs();
        handler.removeCallbacks(mouseStickRunnable);
        mouseStickLoopRunning = false;
        if (xServer != null && xServer.getWinHandler() != null) {
            xServer.getWinHandler().gamepadHandler.setCustomVirtualGamepad(null);
        }
        super.onDetachedFromWindow();
    }

    private void releaseAllActiveInputs() {
        for (ControlLayoutStore.ButtonSpec b : activePointers.values()) {
            if (!b.toggleMode) releaseButton(b, false);
        }
        activePointers.clear();

        for (ActiveStickState st : activeSticks.values()) {
            releaseStickState(st);
        }
        activeSticks.clear();
        handler.removeCallbacks(mouseStickRunnable);
        mouseStickLoopRunning = false;

        if (!toggledButtonIds.isEmpty()) {
            for (ControlLayoutStore.ButtonSpec b : config.buttons) {
                if (toggledButtonIds.contains(b.id)) {
                    releaseButton(b, false);
                }
            }
            toggledButtonIds.clear();
        }

        if (rotatePointerId != -1 && rotateIsDragging && xServer != null) {
            xServer.injectPointerButtonRelease(Pointer.Button.BUTTON_RIGHT);
        }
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
                injectKeySafe(b.actionValue, true);
                break;
            case ControlLayoutStore.ACTION_MOUSE_LEFT:
                xServer.injectPointerButtonPress(Pointer.Button.BUTTON_LEFT);
                break;
            case ControlLayoutStore.ACTION_MOUSE_RIGHT:
                xServer.injectPointerButtonPress(Pointer.Button.BUTTON_RIGHT);
                break;
            case ControlLayoutStore.ACTION_MOUSE_MIDDLE:
                xServer.injectPointerButtonPress(Pointer.Button.BUTTON_MIDDLE);
                break;
            case ControlLayoutStore.ACTION_MOUSE_SCROLL_UP:
                xServer.injectPointerButtonPress(Pointer.Button.BUTTON_SCROLL_UP);
                xServer.injectPointerButtonRelease(Pointer.Button.BUTTON_SCROLL_UP);
                break;
            case ControlLayoutStore.ACTION_MOUSE_SCROLL_DOWN:
                xServer.injectPointerButtonPress(Pointer.Button.BUTTON_SCROLL_DOWN);
                xServer.injectPointerButtonRelease(Pointer.Button.BUTTON_SCROLL_DOWN);
                break;
            case ControlLayoutStore.ACTION_GAMEPAD_BTN:
                setGamepadButton(b.actionValue, true);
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
                injectKeySafe(b.actionValue, false);
                break;
            case ControlLayoutStore.ACTION_MOUSE_LEFT:
                xServer.injectPointerButtonRelease(Pointer.Button.BUTTON_LEFT);
                break;
            case ControlLayoutStore.ACTION_MOUSE_RIGHT:
                xServer.injectPointerButtonRelease(Pointer.Button.BUTTON_RIGHT);
                break;
            case ControlLayoutStore.ACTION_MOUSE_MIDDLE:
                xServer.injectPointerButtonRelease(Pointer.Button.BUTTON_MIDDLE);
                break;
            case ControlLayoutStore.ACTION_GAMEPAD_BTN:
                setGamepadButton(b.actionValue, false);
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

    private void injectKeySafe(String keyName, boolean down) {
        if (xServer == null || keyName == null || keyName.isEmpty()) return;
        try {
            XKeycode kc = XKeycode.valueOf(keyName);
            if (down) xServer.injectKeyPress(kc);
            else xServer.injectKeyRelease(kc);
        } catch (IllegalArgumentException ignored) {}
    }

    private void setGamepadButton(String name, boolean pressed) {
        GamepadState s = virtualGamepad.getGamepadState();
        switch (name) {
            case "A": s.setPressed(ExternalController.IDX_BUTTON_A, pressed); break;
            case "B": s.setPressed(ExternalController.IDX_BUTTON_B, pressed); break;
            case "X": s.setPressed(ExternalController.IDX_BUTTON_X, pressed); break;
            case "Y": s.setPressed(ExternalController.IDX_BUTTON_Y, pressed); break;
            case "L1": s.setPressed(ExternalController.IDX_BUTTON_L1, pressed); break;
            case "R1": s.setPressed(ExternalController.IDX_BUTTON_R1, pressed); break;
            case "L2": s.setPressed(ExternalController.IDX_BUTTON_L2, pressed); break;
            case "R2": s.setPressed(ExternalController.IDX_BUTTON_R2, pressed); break;
            case "L3": s.setPressed(ExternalController.IDX_BUTTON_L3, pressed); break;
            case "R3": s.setPressed(ExternalController.IDX_BUTTON_R3, pressed); break;
            case "SELECT": s.setPressed(ExternalController.IDX_BUTTON_SELECT, pressed); break;
            case "START": s.setPressed(ExternalController.IDX_BUTTON_START, pressed); break;
            case "DPAD_UP": s.dpad[0] = pressed; break;
            case "DPAD_RIGHT": s.dpad[1] = pressed; break;
            case "DPAD_DOWN": s.dpad[2] = pressed; break;
            case "DPAD_LEFT": s.dpad[3] = pressed; break;
            default: return;
        }
        sendVirtualGamepadState();
    }

    private void updateStickState(ActiveStickState st, float rawDx, float rawDy, float radiusPx) {
        if (radiusPx <= 1f) return;
        float nx = rawDx / radiusPx;
        float ny = rawDy / radiusPx;
        float mag = (float) Math.hypot(nx, ny);
        if (mag > 1f) {
            nx /= mag;
            ny /= mag;
        }
        st.normDx = nx;
        st.normDy = ny;

        String type = st.spec.actionType;
        String val = st.spec.actionValue;
        if (ControlLayoutStore.ACTION_JOYSTICK.equals(type)) {
            if (ControlLayoutStore.STICK_GAMEPAD_LEFT.equals(val)) {
                GamepadState s = virtualGamepad.getGamepadState();
                s.thumbLX = Math.abs(nx) < STICK_GAMEPAD_DEADZONE && Math.abs(ny) < STICK_GAMEPAD_DEADZONE ? 0f : nx;
                s.thumbLY = Math.abs(nx) < STICK_GAMEPAD_DEADZONE && Math.abs(ny) < STICK_GAMEPAD_DEADZONE ? 0f : ny;
                sendVirtualGamepadState();
            } else if (ControlLayoutStore.STICK_GAMEPAD_RIGHT.equals(val)) {
                GamepadState s = virtualGamepad.getGamepadState();
                s.thumbRX = Math.abs(nx) < STICK_GAMEPAD_DEADZONE && Math.abs(ny) < STICK_GAMEPAD_DEADZONE ? 0f : nx;
                s.thumbRY = Math.abs(nx) < STICK_GAMEPAD_DEADZONE && Math.abs(ny) < STICK_GAMEPAD_DEADZONE ? 0f : ny;
                sendVirtualGamepadState();
            } else if (ControlLayoutStore.STICK_MOUSE.equals(val)) {
                if (!mouseStickLoopRunning) {
                    mouseStickLoopRunning = true;
                    handler.postDelayed(mouseStickRunnable, MOUSE_STICK_TICK_MS);
                }
            } else {
                applyDirectionalState(st, nx, ny, STICK_KEY_DEADZONE,
                        ControlLayoutStore.STICK_ARROWS.equals(val), false);
            }
        } else if (ControlLayoutStore.ACTION_DPAD.equals(type)) {
            applyDirectionalState(st, nx, ny, DPAD_THRESHOLD,
                    ControlLayoutStore.DPAD_ARROWS.equals(val),
                    ControlLayoutStore.DPAD_GAMEPAD.equals(val));
        }
    }

    private void applyDirectionalState(ActiveStickState st, float nx, float ny, float threshold,
                                       boolean arrows, boolean gamepadDpad) {
        boolean nUp = ny < -threshold;
        boolean nDown = ny > threshold;
        boolean nLeft = nx < -threshold;
        boolean nRight = nx > threshold;

        if (nUp == st.up && nDown == st.down && nLeft == st.left && nRight == st.right) return;

        if (gamepadDpad) {
            GamepadState s = virtualGamepad.getGamepadState();
            s.dpad[0] = nUp;
            s.dpad[1] = nRight;
            s.dpad[2] = nDown;
            s.dpad[3] = nLeft;
            sendVirtualGamepadState();
        } else {
            String kUp = arrows ? "KEY_UP" : "KEY_W";
            String kDown = arrows ? "KEY_DOWN" : "KEY_S";
            String kLeft = arrows ? "KEY_LEFT" : "KEY_A";
            String kRight = arrows ? "KEY_RIGHT" : "KEY_D";
            if (nUp != st.up) injectKeySafe(kUp, nUp);
            if (nDown != st.down) injectKeySafe(kDown, nDown);
            if (nLeft != st.left) injectKeySafe(kLeft, nLeft);
            if (nRight != st.right) injectKeySafe(kRight, nRight);
        }

        st.up = nUp;
        st.down = nDown;
        st.left = nLeft;
        st.right = nRight;
    }

    private void releaseStickState(ActiveStickState st) {
        st.normDx = 0f;
        st.normDy = 0f;
        String type = st.spec.actionType;
        String val = st.spec.actionValue;
        if (ControlLayoutStore.ACTION_JOYSTICK.equals(type)) {
            if (ControlLayoutStore.STICK_GAMEPAD_LEFT.equals(val)) {
                GamepadState s = virtualGamepad.getGamepadState();
                s.thumbLX = 0f;
                s.thumbLY = 0f;
                sendVirtualGamepadState();
            } else if (ControlLayoutStore.STICK_GAMEPAD_RIGHT.equals(val)) {
                GamepadState s = virtualGamepad.getGamepadState();
                s.thumbRX = 0f;
                s.thumbRY = 0f;
                sendVirtualGamepadState();
            } else if (!ControlLayoutStore.STICK_MOUSE.equals(val)) {
                applyDirectionalState(st, 0f, 0f, STICK_KEY_DEADZONE,
                        ControlLayoutStore.STICK_ARROWS.equals(val), false);
            }
        } else if (ControlLayoutStore.ACTION_DPAD.equals(type)) {
            applyDirectionalState(st, 0f, 0f, DPAD_THRESHOLD,
                    ControlLayoutStore.DPAD_ARROWS.equals(val),
                    ControlLayoutStore.DPAD_GAMEPAD.equals(val));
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

    /* --------------------------------------------------------------------- */
    /* Dialogs: Presets, Add Control, Edit Control, Categorized Picker       */
    /* --------------------------------------------------------------------- */

    private AlertDialog createStyledDialog(String title, View content) {
        AlertDialog.Builder b = new AlertDialog.Builder(getContext());
        LinearLayout wrap = new LinearLayout(getContext());
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setBackgroundColor(COL_BG);
        wrap.setPadding(36, 28, 36, 24);

        TextView titleView = new TextView(getContext());
        titleView.setText(title);
        titleView.setTextColor(COL_TEXT);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
        titleView.setTypeface(Typeface.DEFAULT_BOLD);
        titleView.setPadding(0, 0, 0, 16);
        wrap.addView(titleView);
        wrap.addView(content);

        b.setView(wrap);
        AlertDialog dlg = b.create();
        dlg.setOnDismissListener(d -> restoreImmersiveUi());
        if (dlg.getWindow() != null) {
            dlg.getWindow().setBackgroundDrawable(roundBgWithStroke(COL_BG, COL_BORDER, 28f));
        }
        return dlg;
    }

    private void showPresetDialog() {
        LinearLayout list = new LinearLayout(getContext());
        list.setOrientation(LinearLayout.VERTICAL);

        String[] names = {
                "WASD + Chuột (Mặc định)",
                "Point & Click (Gọn nhẹ)",
                "Tay cầm Xbox (2 Analog + D-Pad + ABXY)",
                "Joystick + Hành động",
                "Bố cục trống (Tự tạo từ đầu)"
        };
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            TextView row = makeDialogOptionRow(getContext(), names[i], null, COL_SURFACE);
            list.addView(row);
            row.setOnClickListener(v -> {
                AlertDialog dlg = (AlertDialog) list.getTag();
                if (dlg != null) dlg.dismiss();
                releaseAllActiveInputs();
                switch (idx) {
                    case 0: config = ControlLayoutStore.defaultUnityWasdPreset(); break;
                    case 1: config = ControlLayoutStore.defaultPointClickPreset(); break;
                    case 2: config = ControlLayoutStore.defaultXboxGamepadPreset(); break;
                    case 3: config = ControlLayoutStore.defaultJoystickActionPreset(); break;
                    case 4: config = ControlLayoutStore.emptyCustomPreset(); break;
                }
                selectedButton = null;
                buttonsVisible = true;
                applyMouseConfig();
                saveLayout();
                syncVirtualGamepadRegistration();
                if (editMode) updateEditHint("Đã áp dụng mẫu: " + names[idx]);
                canvasView.invalidate();
            });
        }

        AlertDialog dlg = createStyledDialog("Chọn mẫu điều khiển", list);
        list.setTag(dlg);
        dlg.show();
    }

    private void showAddControlDialog() {
        showCategorizedPickerDialog("Thêm điều khiển mới", item -> {
            String prefix = ControlLayoutStore.ACTION_JOYSTICK.equals(item.actionType) ? "stick"
                    : ControlLayoutStore.ACTION_DPAD.equals(item.actionType) ? "dpad"
                    : ControlLayoutStore.ACTION_GAMEPAD_BTN.equals(item.actionType) ? "gp" : "btn";
            String id = ControlLayoutStore.generateUniqueId(config, prefix);
            float offset = (config.buttons.size() % 5) * 0.03f;
            float spawnX = 0.50f + offset - 0.06f;
            float spawnY = 0.50f + (config.buttons.size() % 3) * 0.04f - 0.04f;
            ControlLayoutStore.ButtonSpec added = new ControlLayoutStore.ButtonSpec(
                    id, item.label, item.actionType, item.actionValue,
                    spawnX, spawnY, 1.0f, true, item.shape, false, ""
            );
            config.buttons.add(added);
            selectedButton = added;
            buttonsVisible = true;
            syncVirtualGamepadRegistration();
            updateEditHint(added);
            canvasView.invalidate();
        });
    }

    private void showCategorizedPickerDialog(String title, PickerCallback callback) {
        Context ctx = getContext();
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);

        // Category tab row
        LinearLayout tabs = new LinearLayout(ctx);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setPadding(0, 0, 0, 12);

        String[] tabNames = {"Bàn phím", "Tay cầm", "Joystick", "Chuột"};
        TextView[] tabButtons = new TextView[tabNames.length];

        ScrollView scroll = new ScrollView(ctx);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (int) (240 * getResources().getDisplayMetrics().density)
        ));
        GridLayout grid = new GridLayout(ctx);
        grid.setColumnCount(4);
        scroll.addView(grid);

        final AlertDialog[] holder = new AlertDialog[1];

        final Runnable[] renderTab = new Runnable[tabNames.length];
        for (int t = 0; t < tabNames.length; t++) {
            final int tabIdx = t;
            renderTab[t] = () -> {
                for (int i = 0; i < tabButtons.length; i++) {
                    tabButtons[i].setBackground(roundBg(i == tabIdx ? COL_ACCENT : COL_SURFACE, 18f));
                    tabButtons[i].setTextColor(i == tabIdx ? Color.BLACK : COL_TEXT);
                }
                grid.removeAllViews();
                grid.setColumnCount(tabIdx == 2 || tabIdx == 3 ? 2 : 4);
                PickerItem[] items = getPickerItemsForTab(tabIdx);
                for (PickerItem item : items) {
                    TextView cell = new TextView(ctx);
                    cell.setText(tabIdx >= 2 ? item.label + "\n" + item.desc : item.label);
                    cell.setTextColor(COL_TEXT);
                    cell.setTextSize(TypedValue.COMPLEX_UNIT_SP, tabIdx >= 2 ? 12f : 13f);
                    cell.setGravity(Gravity.CENTER);
                    cell.setPadding(16, 18, 16, 18);
                    cell.setBackground(roundBgWithStroke(COL_SURFACE, COL_BORDER, 14f));
                    GridLayout.LayoutParams glp = new GridLayout.LayoutParams();
                    glp.width = 0;
                    glp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
                    glp.setMargins(6, 6, 6, 6);
                    cell.setLayoutParams(glp);
                    cell.setOnClickListener(v -> {
                        if (holder[0] != null) holder[0].dismiss();
                        callback.onPicked(item);
                    });
                    grid.addView(cell);
                }
            };

            TextView tb = new TextView(ctx);
            tb.setText(tabNames[t]);
            tb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            tb.setTypeface(Typeface.DEFAULT_BOLD);
            tb.setGravity(Gravity.CENTER);
            tb.setPadding(18, 10, 18, 10);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
            );
            tlp.leftMargin = t == 0 ? 0 : 6;
            tlp.rightMargin = t == tabNames.length - 1 ? 0 : 6;
            tb.setLayoutParams(tlp);
            tb.setOnClickListener(v -> renderTab[tabIdx].run());
            tabButtons[t] = tb;
            tabs.addView(tb);
        }

        root.addView(tabs);
        root.addView(scroll);

        holder[0] = createStyledDialog(title, root);
        renderTab[0].run();
        holder[0].show();
    }

    private static PickerItem[] getPickerItemsForTab(int tabIdx) {
        if (tabIdx == 1) {
            return new PickerItem[]{
                    new PickerItem("A", "Nút A", ControlLayoutStore.ACTION_GAMEPAD_BTN, "A", ControlLayoutStore.SHAPE_CIRCLE),
                    new PickerItem("B", "Nút B", ControlLayoutStore.ACTION_GAMEPAD_BTN, "B", ControlLayoutStore.SHAPE_CIRCLE),
                    new PickerItem("X", "Nút X", ControlLayoutStore.ACTION_GAMEPAD_BTN, "X", ControlLayoutStore.SHAPE_CIRCLE),
                    new PickerItem("Y", "Nút Y", ControlLayoutStore.ACTION_GAMEPAD_BTN, "Y", ControlLayoutStore.SHAPE_CIRCLE),
                    new PickerItem("LB", "Vai trái", ControlLayoutStore.ACTION_GAMEPAD_BTN, "L1", ControlLayoutStore.SHAPE_PILL),
                    new PickerItem("RB", "Vai phải", ControlLayoutStore.ACTION_GAMEPAD_BTN, "R1", ControlLayoutStore.SHAPE_PILL),
                    new PickerItem("LT", "Cò trái", ControlLayoutStore.ACTION_GAMEPAD_BTN, "L2", ControlLayoutStore.SHAPE_PILL),
                    new PickerItem("RT", "Cò phải", ControlLayoutStore.ACTION_GAMEPAD_BTN, "R2", ControlLayoutStore.SHAPE_PILL),
                    new PickerItem("L3", "Nhấn LS", ControlLayoutStore.ACTION_GAMEPAD_BTN, "L3", ControlLayoutStore.SHAPE_CIRCLE),
                    new PickerItem("R3", "Nhấn RS", ControlLayoutStore.ACTION_GAMEPAD_BTN, "R3", ControlLayoutStore.SHAPE_CIRCLE),
                    new PickerItem("Sel", "Select", ControlLayoutStore.ACTION_GAMEPAD_BTN, "SELECT", ControlLayoutStore.SHAPE_PILL),
                    new PickerItem("Start", "Start", ControlLayoutStore.ACTION_GAMEPAD_BTN, "START", ControlLayoutStore.SHAPE_PILL),
                    new PickerItem("D↑", "D-Pad Lên", ControlLayoutStore.ACTION_GAMEPAD_BTN, "DPAD_UP", ControlLayoutStore.SHAPE_ROUND_RECT),
                    new PickerItem("D↓", "D-Pad Xuống", ControlLayoutStore.ACTION_GAMEPAD_BTN, "DPAD_DOWN", ControlLayoutStore.SHAPE_ROUND_RECT),
                    new PickerItem("D←", "D-Pad Trái", ControlLayoutStore.ACTION_GAMEPAD_BTN, "DPAD_LEFT", ControlLayoutStore.SHAPE_ROUND_RECT),
                    new PickerItem("D→", "D-Pad Phải", ControlLayoutStore.ACTION_GAMEPAD_BTN, "DPAD_RIGHT", ControlLayoutStore.SHAPE_ROUND_RECT)
            };
        }
        if (tabIdx == 2) {
            return new PickerItem[]{
                    new PickerItem("WASD", "Joystick 360°", ControlLayoutStore.ACTION_JOYSTICK, ControlLayoutStore.STICK_WASD, ControlLayoutStore.SHAPE_CIRCLE),
                    new PickerItem("↑↓←→", "Joystick Mũi tên", ControlLayoutStore.ACTION_JOYSTICK, ControlLayoutStore.STICK_ARROWS, ControlLayoutStore.SHAPE_CIRCLE),
                    new PickerItem("LS", "Cần Analog Trái", ControlLayoutStore.ACTION_JOYSTICK, ControlLayoutStore.STICK_GAMEPAD_LEFT, ControlLayoutStore.SHAPE_CIRCLE),
                    new PickerItem("RS", "Cần Analog Phải", ControlLayoutStore.ACTION_JOYSTICK, ControlLayoutStore.STICK_GAMEPAD_RIGHT, ControlLayoutStore.SHAPE_CIRCLE),
                    new PickerItem("Chuột", "Joystick Chuột", ControlLayoutStore.ACTION_JOYSTICK, ControlLayoutStore.STICK_MOUSE, ControlLayoutStore.SHAPE_CIRCLE),
                    new PickerItem("D-Pad", "D-Pad WASD", ControlLayoutStore.ACTION_DPAD, ControlLayoutStore.DPAD_WASD, ControlLayoutStore.SHAPE_ROUND_RECT),
                    new PickerItem("D-Pad", "D-Pad Mũi tên", ControlLayoutStore.ACTION_DPAD, ControlLayoutStore.DPAD_ARROWS, ControlLayoutStore.SHAPE_ROUND_RECT),
                    new PickerItem("D-Pad", "D-Pad Tay cầm", ControlLayoutStore.ACTION_DPAD, ControlLayoutStore.DPAD_GAMEPAD, ControlLayoutStore.SHAPE_ROUND_RECT)
            };
        }
        if (tabIdx == 3) {
            return new PickerItem[]{
                    new PickerItem("Trái", "Chuột trái", ControlLayoutStore.ACTION_MOUSE_LEFT, "", ControlLayoutStore.SHAPE_ROUND_RECT),
                    new PickerItem("Phải", "Chuột phải", ControlLayoutStore.ACTION_MOUSE_RIGHT, "", ControlLayoutStore.SHAPE_ROUND_RECT),
                    new PickerItem("Giữa", "Chuột giữa", ControlLayoutStore.ACTION_MOUSE_MIDDLE, "", ControlLayoutStore.SHAPE_ROUND_RECT),
                    new PickerItem("Xoay", "Chạm=Phải · Kéo=Camera", ControlLayoutStore.ACTION_ROTATE_RIGHT, "", ControlLayoutStore.SHAPE_CIRCLE),
                    new PickerItem("Cuộn↑", "Cuộn lên", ControlLayoutStore.ACTION_MOUSE_SCROLL_UP, "", ControlLayoutStore.SHAPE_PILL),
                    new PickerItem("Cuộn↓", "Cuộn xuống", ControlLayoutStore.ACTION_MOUSE_SCROLL_DOWN, "", ControlLayoutStore.SHAPE_PILL)
            };
        }
        // Tab 0: Full useful keyboard keys
        return new PickerItem[]{
                keyItem("W", "KEY_W"), keyItem("A", "KEY_A"), keyItem("S", "KEY_S"), keyItem("D", "KEY_D"),
                keyItem("↑", "KEY_UP"), keyItem("↓", "KEY_DOWN"), keyItem("←", "KEY_LEFT"), keyItem("→", "KEY_RIGHT"),
                keyItem("Space", "KEY_SPACE"), keyItem("Shift", "KEY_SHIFT_L"), keyItem("Ctrl", "KEY_CTRL_L"), keyItem("Alt", "KEY_ALT_L"),
                keyItem("Esc", "KEY_ESC"), keyItem("Enter", "KEY_ENTER"), keyItem("Tab", "KEY_TAB"), keyItem("Bksp", "KEY_BKSP"),
                keyItem("Del", "KEY_DEL"), keyItem("Ins", "KEY_INSERT"), keyItem("Home", "KEY_HOME"), keyItem("End", "KEY_END"),
                keyItem("Q", "KEY_Q"), keyItem("E", "KEY_E"), keyItem("R", "KEY_R"), keyItem("T", "KEY_T"),
                keyItem("F", "KEY_F"), keyItem("G", "KEY_G"), keyItem("H", "KEY_H"), keyItem("I", "KEY_I"),
                keyItem("J", "KEY_J"), keyItem("K", "KEY_K"), keyItem("L", "KEY_L"), keyItem("Z", "KEY_Z"),
                keyItem("X", "KEY_X"), keyItem("C", "KEY_C"), keyItem("V", "KEY_V"), keyItem("B", "KEY_B"),
                keyItem("N", "KEY_N"), keyItem("M", "KEY_M"), keyItem("O", "KEY_O"), keyItem("P", "KEY_P"),
                keyItem("U", "KEY_U"), keyItem("Y", "KEY_Y"), keyItem("PgUp", "KEY_PRIOR"), keyItem("PgDn", "KEY_NEXT"),
                keyItem("1", "KEY_1"), keyItem("2", "KEY_2"), keyItem("3", "KEY_3"), keyItem("4", "KEY_4"),
                keyItem("5", "KEY_5"), keyItem("6", "KEY_6"), keyItem("7", "KEY_7"), keyItem("8", "KEY_8"),
                keyItem("9", "KEY_9"), keyItem("0", "KEY_0"), keyItem("-", "KEY_MINUS"), keyItem("=", "KEY_EQUAL"),
                keyItem("F1", "KEY_F1"), keyItem("F2", "KEY_F2"), keyItem("F3", "KEY_F3"), keyItem("F4", "KEY_F4"),
                keyItem("F5", "KEY_F5"), keyItem("F6", "KEY_F6"), keyItem("F7", "KEY_F7"), keyItem("F8", "KEY_F8"),
                keyItem("F9", "KEY_F9"), keyItem("F10", "KEY_F10"), keyItem("F11", "KEY_F11"), keyItem("F12", "KEY_F12"),
                keyItem("[", "KEY_BRACKET_LEFT"), keyItem("]", "KEY_BRACKET_RIGHT"), keyItem(",", "KEY_COMMA"), keyItem(".", "KEY_PERIOD")
        };
    }

    private static PickerItem keyItem(String label, String keycode) {
        return new PickerItem(label, keycode, ControlLayoutStore.ACTION_KEY, keycode, ControlLayoutStore.SHAPE_ROUND_RECT);
    }

    private void showEditControlDialog(final ControlLayoutStore.ButtonSpec b) {
        Context ctx = getContext();
        ScrollView scroll = new ScrollView(ctx);
        LinearLayout form = new LinearLayout(ctx);
        form.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(form);

        // Label input
        TextView lblTitle = makeSectionLabel(ctx, "Tên hiển thị trên nút");
        form.addView(lblTitle);
        EditText labelInput = new EditText(ctx);
        labelInput.setText(b.label);
        labelInput.setTextColor(COL_TEXT);
        labelInput.setHintTextColor(COL_TEXT_SUB);
        labelInput.setInputType(InputType.TYPE_CLASS_TEXT);
        labelInput.setSingleLine(true);
        labelInput.setPadding(24, 16, 24, 16);
        labelInput.setBackground(roundBgWithStroke(COL_SURFACE, COL_BORDER, 14f));
        form.addView(labelInput);

        // Action binding row
        form.addView(makeSectionLabel(ctx, "Chức năng / Phím gán"));
        TextView actionBtn = makeDialogOptionRow(ctx,
                ControlLayoutStore.describeAction(b.actionType, b.actionValue),
                "Chạm để đổi phím / joystick / tay cầm",
                COL_SURFACE);
        form.addView(actionBtn);

        final String[] pendingType = {b.actionType};
        final String[] pendingVal = {b.actionValue};
        actionBtn.setOnClickListener(v -> showCategorizedPickerDialog("Đổi chức năng nút", item -> {
            pendingType[0] = item.actionType;
            pendingVal[0] = item.actionValue;
            actionBtn.setText(ControlLayoutStore.describeAction(item.actionType, item.actionValue) + "\nChạm để đổi lại");
            if (labelInput.getText().toString().trim().equals(b.label)) {
                labelInput.setText(item.label);
            }
        }));

        // Shape selector (hidden for Joysticks/D-Pads)
        final String[] pendingShape = {b.shape};
        if (!b.isStick() && !b.isDpad()) {
            form.addView(makeSectionLabel(ctx, "Hình dáng"));
            LinearLayout shapesRow = new LinearLayout(ctx);
            shapesRow.setOrientation(LinearLayout.HORIZONTAL);
            String[] sVals = {ControlLayoutStore.SHAPE_ROUND_RECT, ControlLayoutStore.SHAPE_CIRCLE, ControlLayoutStore.SHAPE_PILL};
            String[] sLabels = {"Bo góc", "Tròn", "Dài"};
            TextView[] sBtns = new TextView[sVals.length];
            for (int i = 0; i < sVals.length; i++) {
                final int idx = i;
                TextView sb = new TextView(ctx);
                sb.setText(sLabels[i]);
                sb.setGravity(Gravity.CENTER);
                sb.setPadding(16, 12, 16, 12);
                sb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                slp.setMargins(i == 0 ? 0 : 6, 0, i == 2 ? 0 : 6, 0);
                sb.setLayoutParams(slp);
                sb.setOnClickListener(v -> {
                    pendingShape[0] = sVals[idx];
                    for (int k = 0; k < sBtns.length; k++) {
                        sBtns[k].setBackground(roundBg(k == idx ? COL_ACCENT : COL_SURFACE, 14f));
                        sBtns[k].setTextColor(k == idx ? Color.BLACK : COL_TEXT);
                    }
                });
                sBtns[i] = sb;
                shapesRow.addView(sb);
            }
            for (int k = 0; k < sBtns.length; k++) {
                boolean active = sVals[k].equals(pendingShape[0]);
                sBtns[k].setBackground(roundBg(active ? COL_ACCENT : COL_SURFACE, 14f));
                sBtns[k].setTextColor(active ? Color.BLACK : COL_TEXT);
            }
            form.addView(shapesRow);
        }

        // Toggle-hold switch (only for normal buttons)
        final Switch toggleSwitch;
        if (!b.isStick() && !b.isDpad()) {
            toggleSwitch = new Switch(ctx);
            toggleSwitch.setText("Chế độ giữ bật/tắt (Toggle)");
            toggleSwitch.setTextColor(COL_TEXT);
            toggleSwitch.setChecked(b.toggleMode);
            toggleSwitch.setPadding(0, 18, 0, 8);
            form.addView(toggleSwitch);
        } else {
            toggleSwitch = null;
        }

        // Color swatches
        form.addView(makeSectionLabel(ctx, "Màu sắc"));
        LinearLayout colorRow = new LinearLayout(ctx);
        colorRow.setOrientation(LinearLayout.HORIZONTAL);
        final String[] pendingColor = {b.colorHex};
        final View[] swatchViews = new View[COLOR_SWATCHES.length];
        for (int i = 0; i < COLOR_SWATCHES.length; i++) {
            final int idx = i;
            final String hex = COLOR_SWATCHES[i];
            TextView sw = new TextView(ctx);
            sw.setGravity(Gravity.CENTER);
            sw.setTextSize(10f);
            if (hex.isEmpty()) {
                sw.setText("Tự");
                sw.setTextColor(COL_TEXT);
            }
            LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(0, 68, 1f);
            swLp.setMargins(4, 0, 4, 0);
            sw.setLayoutParams(swLp);
            sw.setOnClickListener(v -> {
                pendingColor[0] = hex;
                refreshSwatches(swatchViews, hex);
            });
            swatchViews[i] = sw;
            colorRow.addView(sw);
        }
        refreshSwatches(swatchViews, pendingColor[0]);
        form.addView(colorRow);

        // Size row
        form.addView(makeSectionLabel(ctx, "Kích thước"));
        LinearLayout sizeRow = new LinearLayout(ctx);
        sizeRow.setOrientation(LinearLayout.HORIZONTAL);
        sizeRow.setGravity(Gravity.CENTER_VERTICAL);
        final float[] pendingScale = {b.scale};
        TextView sizeVal = new TextView(ctx);
        sizeVal.setText(Math.round(pendingScale[0] * 100f) + "%");
        sizeVal.setTextColor(COL_TEXT);
        sizeVal.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        sizeVal.setGravity(Gravity.CENTER);
        sizeVal.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button minusBtn = makeBarAction(ctx, "  −  ", COL_SURFACE, v -> {
            pendingScale[0] = Math.max(ControlLayoutStore.MIN_SCALE, pendingScale[0] - 0.1f);
            sizeVal.setText(Math.round(pendingScale[0] * 100f) + "%");
        });
        Button plusBtn = makeBarAction(ctx, "  +  ", COL_SURFACE, v -> {
            pendingScale[0] = Math.min(ControlLayoutStore.MAX_SCALE, pendingScale[0] + 0.1f);
            sizeVal.setText(Math.round(pendingScale[0] * 100f) + "%");
        });
        sizeRow.addView(minusBtn);
        sizeRow.addView(sizeVal);
        sizeRow.addView(plusBtn);
        form.addView(sizeRow);

        // Footer action buttons: Duplicate, Delete, Save
        LinearLayout footer = new LinearLayout(ctx);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setPadding(0, 24, 0, 0);

        final AlertDialog[] holder = new AlertDialog[1];

        Button dupBtn = makeBarAction(ctx, "Nhân đôi", COL_SURFACE, v -> {
            String newId = ControlLayoutStore.generateUniqueId(config, b.isStick() ? "stick" : "btn");
            ControlLayoutStore.ButtonSpec copy = b.copyWithOffset(newId, 0.05f, 0.05f);
            config.buttons.add(copy);
            selectedButton = copy;
            syncVirtualGamepadRegistration();
            updateEditHint(copy);
            canvasView.invalidate();
            if (holder[0] != null) holder[0].dismiss();
        });
        dupBtn.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button delBtn = makeBarAction(ctx, "Xóa nút", Color.parseColor("#7F1D1D"), v -> {
            config.buttons.remove(b);
            toggledButtonIds.remove(b.id);
            if (selectedButton == b) selectedButton = null;
            syncVirtualGamepadRegistration();
            updateEditHint("Đã xóa nút " + b.label);
            canvasView.invalidate();
            if (holder[0] != null) holder[0].dismiss();
        });
        LinearLayout.LayoutParams delLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        delLp.leftMargin = 8;
        delLp.rightMargin = 8;
        delBtn.setLayoutParams(delLp);

        Button saveBtn = makeBarAction(ctx, "Lưu", COL_ACCENT, v -> {
            String newLabel = labelInput.getText().toString().trim();
            if (!newLabel.isEmpty()) b.label = newLabel;
            b.actionType = pendingType[0];
            b.actionValue = pendingVal[0];
            b.shape = ControlLayoutStore.normalizeShape(pendingShape[0]);
            b.colorHex = ControlLayoutStore.normalizeColorHex(pendingColor[0]);
            b.scale = pendingScale[0];
            if (toggleSwitch != null) b.toggleMode = toggleSwitch.isChecked();
            syncVirtualGamepadRegistration();
            updateEditHint(b);
            canvasView.invalidate();
            if (holder[0] != null) holder[0].dismiss();
        });
        saveBtn.setTextColor(Color.BLACK);
        saveBtn.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        footer.addView(dupBtn);
        footer.addView(delBtn);
        footer.addView(saveBtn);
        form.addView(footer);

        holder[0] = createStyledDialog("Tùy chỉnh: " + b.label, scroll);
        holder[0].show();
    }

    private static void refreshSwatches(View[] views, String selectedHex) {
        for (int i = 0; i < views.length; i++) {
            String hex = COLOR_SWATCHES[i];
            int fill = hex.isEmpty() ? Color.parseColor("#1E293B") : Color.parseColor(hex);
            boolean sel = hex.equalsIgnoreCase(selectedHex == null ? "" : selectedHex);
            views[i].setBackground(roundBgWithStroke(fill, sel ? COL_ACCENT_LIGHT : COL_BORDER, 14f));
        }
    }

    private static TextView makeSectionLabel(Context ctx, String text) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(COL_TEXT_SUB);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tv.setPadding(0, 14, 0, 6);
        return tv;
    }

    private static TextView makeDialogOptionRow(Context ctx, String title, String subtitle, int bgColor) {
        TextView tv = new TextView(ctx);
        tv.setText(subtitle == null ? title : title + "\n" + subtitle);
        tv.setTextColor(COL_TEXT);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        tv.setPadding(24, 18, 24, 18);
        tv.setBackground(roundBgWithStroke(bgColor, COL_BORDER, 14f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = 10;
        tv.setLayoutParams(lp);
        return tv;
    }

    /* --------------------------------------------------------------------- */
    /* Canvas Rendering & Multi-Touch Handling                               */
    /* --------------------------------------------------------------------- */

    private class OverlayCanvasView extends View {
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF tmpRect = new RectF();

        OverlayCanvasView(Context context) {
            super(context);
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeWidth(3f);
            textPaint.setColor(Color.WHITE);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTypeface(Typeface.DEFAULT_BOLD);
            gridPaint.setColor(Color.argb(30, 255, 255, 255));
            gridPaint.setStrokeWidth(1f);
        }

        private float baseButtonRadiusPx() {
            return 28f * getResources().getDisplayMetrics().density;
        }

        private float baseStickRadiusPx() {
            return 54f * getResources().getDisplayMetrics().density;
        }

        private float controlRadius(ControlLayoutStore.ButtonSpec b) {
            return (b.isStick() || b.isDpad() ? baseStickRadiusPx() : baseButtonRadiusPx()) * b.scale;
        }

        private void computeRect(ControlLayoutStore.ButtonSpec b, RectF out) {
            float cx = b.normX * getWidth();
            float cy = b.normY * getHeight();
            float r = controlRadius(b);
            if (!b.isStick() && !b.isDpad() && ControlLayoutStore.SHAPE_PILL.equals(b.shape)) {
                out.set(cx - r * 1.45f, cy - r * 0.72f, cx + r * 1.45f, cy + r * 0.72f);
            } else {
                out.set(cx - r, cy - r, cx + r, cy + r);
            }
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

        private ActiveStickState findStickState(ControlLayoutStore.ButtonSpec b) {
            for (ActiveStickState st : activeSticks.values()) {
                if (st.spec == b) return st;
            }
            return null;
        }

        private int resolveBaseColor(ControlLayoutStore.ButtonSpec b) {
            if (b.colorHex != null && !b.colorHex.isEmpty()) {
                try {
                    return Color.parseColor(b.colorHex);
                } catch (IllegalArgumentException ignored) {}
            }
            if (ControlLayoutStore.ACTION_ROTATE_RIGHT.equals(b.actionType)) return Color.rgb(14, 116, 144);
            if (ControlLayoutStore.ACTION_MOUSE_LEFT.equals(b.actionType)
                    || ControlLayoutStore.ACTION_MOUSE_MIDDLE.equals(b.actionType)
                    || ControlLayoutStore.ACTION_MOUSE_RIGHT.equals(b.actionType)) return Color.rgb(16, 122, 92);
            if (b.isGamepadAction()) return Color.rgb(22, 78, 120);
            return Color.rgb(30, 41, 59);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (!buttonsVisible && !editMode) return;
            int w = getWidth();
            int h = getHeight();
            if (w == 0 || h == 0) return;

            if (editMode) {
                canvas.drawColor(Color.argb(90, 7, 10, 18));
                int cols = 12;
                int rows = 6;
                for (int i = 1; i < cols; i++) {
                    float gx = (w * i) / (float) cols;
                    canvas.drawLine(gx, 0, gx, h, gridPaint);
                }
                for (int j = 1; j < rows; j++) {
                    float gy = (h * j) / (float) rows;
                    canvas.drawLine(0, gy, w, gy, gridPaint);
                }
            }

            int alpha = Math.round(config.opacity * 255f);
            for (ControlLayoutStore.ButtonSpec b : config.buttons) {
                if (!b.visible && !editMode) continue;
                computeRect(b, tmpRect);
                boolean isSelected = editMode && b == selectedButton;
                int baseColor = resolveBaseColor(b);

                if (b.isStick()) {
                    drawJoystick(canvas, b, tmpRect, alpha, isSelected, baseColor);
                } else if (b.isDpad()) {
                    drawDpad(canvas, b, tmpRect, alpha, isSelected, baseColor);
                } else {
                    drawButton(canvas, b, tmpRect, alpha, isSelected, baseColor);
                }
            }
        }

        private void drawJoystick(Canvas canvas, ControlLayoutStore.ButtonSpec b, RectF rect,
                                  int alpha, boolean selected, int baseColor) {
            ActiveStickState st = findStickState(b);
            int drawAlpha = !b.visible ? 55 : alpha;
            float cx = rect.centerX();
            float cy = rect.centerY();
            float r = rect.width() * 0.5f;

            fillPaint.setColor(Color.argb(Math.max(40, drawAlpha / 2), Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor)));
            canvas.drawCircle(cx, cy, r, fillPaint);

            strokePaint.setColor(selected ? COL_ACCENT_LIGHT : Color.argb(drawAlpha, 226, 232, 240));
            strokePaint.setStrokeWidth(selected ? 5f : 3f);
            canvas.drawCircle(cx, cy, r, strokePaint);

            float kx = cx + (st != null ? st.normDx * r * 0.58f : 0f);
            float ky = cy + (st != null ? st.normDy * r * 0.58f : 0f);
            int knobAlpha = Math.min(255, drawAlpha + (st != null ? 80 : 30));
            fillPaint.setColor(Color.argb(knobAlpha, st != null ? 10 : 77, st != null ? 132 : 184, st != null ? 214 : 255));
            canvas.drawCircle(kx, ky, r * 0.36f, fillPaint);

            textPaint.setAlpha(Math.max(120, knobAlpha));
            textPaint.setTextSize(Math.max(16f, r * 0.24f));
            Paint.FontMetrics fm = textPaint.getFontMetrics();
            canvas.drawText(b.label, kx, ky - (fm.ascent + fm.descent) * 0.5f, textPaint);
        }

        private void drawDpad(Canvas canvas, ControlLayoutStore.ButtonSpec b, RectF rect,
                              int alpha, boolean selected, int baseColor) {
            ActiveStickState st = findStickState(b);
            int drawAlpha = !b.visible ? 55 : alpha;
            float cx = rect.centerX();
            float cy = rect.centerY();
            float r = rect.width() * 0.5f;
            float armW = r * 0.36f;

            fillPaint.setColor(Color.argb(Math.max(40, drawAlpha / 2), Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor)));
            canvas.drawCircle(cx, cy, r, fillPaint);
            strokePaint.setColor(selected ? COL_ACCENT_LIGHT : Color.argb(drawAlpha, 226, 232, 240));
            strokePaint.setStrokeWidth(selected ? 5f : 3f);
            canvas.drawCircle(cx, cy, r, strokePaint);

            // 4 arms
            drawDpadArm(canvas, cx - armW, cy - r * 0.92f, cx + armW, cy - armW * 0.5f, st != null && st.up, drawAlpha);
            drawDpadArm(canvas, cx - armW, cy + armW * 0.5f, cx + armW, cy + r * 0.92f, st != null && st.down, drawAlpha);
            drawDpadArm(canvas, cx - r * 0.92f, cy - armW, cx - armW * 0.5f, cy + armW, st != null && st.left, drawAlpha);
            drawDpadArm(canvas, cx + armW * 0.5f, cy - armW, cx + r * 0.92f, cy + armW, st != null && st.right, drawAlpha);
        }

        private void drawDpadArm(Canvas canvas, float l, float t, float r, float b, boolean active, int alpha) {
            int a = active ? Math.min(255, alpha + 95) : alpha;
            fillPaint.setColor(active ? Color.argb(a, 10, 132, 214) : Color.argb(a, 51, 65, 85));
            tmpRect.set(l, t, r, b);
            canvas.drawRoundRect(tmpRect, 12f, 12f, fillPaint);
        }

        private void drawButton(Canvas canvas, ControlLayoutStore.ButtonSpec b, RectF rect,
                                int alpha, boolean selected, int baseColor) {
            boolean pressed = activePointers.containsValue(b) || toggledButtonIds.contains(b.id);
            int drawAlpha = !b.visible ? 55 : (pressed ? Math.min(255, alpha + 90) : alpha);

            int fillRgb = pressed ? COL_ACCENT : baseColor;
            fillPaint.setColor(Color.argb(drawAlpha, Color.red(fillRgb), Color.green(fillRgb), Color.blue(fillRgb)));

            strokePaint.setStrokeWidth(selected ? 5f : (pressed ? 4f : 3f));
            strokePaint.setColor(selected ? COL_ACCENT_LIGHT
                    : (pressed ? COL_ACCENT_LIGHT : Color.argb(drawAlpha, 226, 232, 240)));

            if (ControlLayoutStore.SHAPE_CIRCLE.equals(b.shape)) {
                float cx = rect.centerX();
                float cy = rect.centerY();
                float rad = Math.min(rect.width(), rect.height()) * 0.5f;
                canvas.drawCircle(cx, cy, rad, fillPaint);
                canvas.drawCircle(cx, cy, rad, strokePaint);
            } else if (ControlLayoutStore.SHAPE_PILL.equals(b.shape)) {
                float rad = rect.height() * 0.5f;
                canvas.drawRoundRect(rect, rad, rad, fillPaint);
                canvas.drawRoundRect(rect, rad, rad, strokePaint);
            } else {
                float rad = rect.height() * 0.26f;
                canvas.drawRoundRect(rect, rad, rad, fillPaint);
                canvas.drawRoundRect(rect, rad, rad, strokePaint);
            }

            textPaint.setAlpha(Math.max(100, drawAlpha));
            float baseText = Math.min(rect.height() * 0.30f, rect.width() * 0.42f);
            textPaint.setTextSize(Math.max(15f, baseText));
            Paint.FontMetrics fm = textPaint.getFontMetrics();
            float textY = rect.centerY() - (fm.ascent + fm.descent) * 0.5f;
            canvas.drawText(b.label, rect.centerX(), textY, textPaint);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (!buttonsVisible && !editMode) return false;

            if (editMode) {
                float x = event.getX();
                float y = event.getY();
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN: {
                        ControlLayoutStore.ButtonSpec hit = hitTest(x, y, true);
                        long now = SystemClock.uptimeMillis();
                        if (hit != null && hit == lastEditTapButton && (now - lastEditTapMs) < EDIT_DOUBLE_TAP_MS) {
                            lastEditTapMs = 0L;
                            lastEditTapButton = null;
                            selectedButton = hit;
                            showEditControlDialog(hit);
                            return true;
                        }
                        lastEditTapMs = now;
                        lastEditTapButton = hit;
                        selectedButton = hit;
                        if (selectedButton != null) {
                            editDragOffsetX = x - selectedButton.normX * getWidth();
                            editDragOffsetY = y - selectedButton.normY * getHeight();
                            updateEditHint(selectedButton);
                        } else {
                            updateEditHint("Chạm chọn 1 nút · Bấm + Thêm để tạo mới");
                        }
                        invalidate();
                        return true;
                    }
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

            // Play mode: claim ONLY pointers hitting a visible control.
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
                        if (hit.isStick() || hit.isDpad()) {
                            ActiveStickState st = new ActiveStickState(hit);
                            activeSticks.put(pid, st);
                            updateStickState(st, x - hit.normX * getWidth(), y - hit.normY * getHeight(), controlRadius(hit));
                        } else {
                            activePointers.put(pid, hit);
                            if (ControlLayoutStore.ACTION_ROTATE_RIGHT.equals(hit.actionType)) {
                                rotatePointerId = pid;
                                rotateDownMs = SystemClock.uptimeMillis();
                                rotateStartX = rotateLastX = x;
                                rotateStartY = rotateLastY = y;
                                rotateIsDragging = false;
                            } else if (hit.toggleMode
                                    && !ControlLayoutStore.ACTION_MOUSE_SCROLL_UP.equals(hit.actionType)
                                    && !ControlLayoutStore.ACTION_MOUSE_SCROLL_DOWN.equals(hit.actionType)) {
                                if (toggledButtonIds.contains(hit.id)) {
                                    toggledButtonIds.remove(hit.id);
                                    releaseButton(hit, false);
                                } else {
                                    toggledButtonIds.add(hit.id);
                                    pressButton(hit);
                                }
                            } else {
                                pressButton(hit);
                            }
                        }
                        invalidate();
                        return true;
                    }
                    // True simultaneous multi-touch forwarding when another finger holds a control
                    if (action == MotionEvent.ACTION_POINTER_DOWN && touchpadPointerId == -1 && touchpadView != null) {
                        touchpadPointerId = pid;
                        touchpadView.mouseMove(x, y, MotionEvent.ACTION_DOWN);
                        return true;
                    }
                    return false;
                }
                case MotionEvent.ACTION_MOVE: {
                    boolean handled = false;
                    if (!activeSticks.isEmpty()) {
                        for (Map.Entry<Integer, ActiveStickState> e : activeSticks.entrySet()) {
                            int sIdx = event.findPointerIndex(e.getKey());
                            if (sIdx >= 0) {
                                ActiveStickState st = e.getValue();
                                updateStickState(st,
                                        event.getX(sIdx) - st.spec.normX * getWidth(),
                                        event.getY(sIdx) - st.spec.normY * getHeight(),
                                        controlRadius(st.spec));
                                handled = true;
                            }
                        }
                        invalidate();
                    }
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
                            handled = true;
                        }
                    }
                    if (touchpadPointerId != -1 && touchpadView != null) {
                        int tIdx = event.findPointerIndex(touchpadPointerId);
                        if (tIdx >= 0) {
                            touchpadView.mouseMove(event.getX(tIdx), event.getY(tIdx), MotionEvent.ACTION_MOVE);
                            handled = true;
                        } else {
                            touchpadView.mouseMove(0f, 0f, MotionEvent.ACTION_UP);
                            touchpadPointerId = -1;
                        }
                    }
                    return handled || !activePointers.isEmpty();
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_POINTER_UP:
                case MotionEvent.ACTION_CANCEL: {
                    if (action == MotionEvent.ACTION_CANCEL) {
                        releaseAllActiveInputs();
                        return true;
                    }
                    ActiveStickState st = activeSticks.remove(pid);
                    if (st != null) {
                        releaseStickState(st);
                        invalidate();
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
                        if (pid == rotatePointerId) {
                            boolean wasTap = !rotateIsDragging && (SystemClock.uptimeMillis() - rotateDownMs) < ROTATE_TAP_MS;
                            releaseButton(b, wasTap);
                            rotatePointerId = -1;
                            rotateIsDragging = false;
                        } else if (!b.toggleMode) {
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
        tv.setTextColor(COL_TEXT);
        tv.setGravity(Gravity.CENTER);
        tv.setBackground(roundBgWithStroke(bgColor, COL_BORDER, 999f));
        return tv;
    }

    private static Button makeBarAction(Context context, String label, int bgColor, OnClickListener onClick) {
        Button btn = new Button(context);
        btn.setText(label);
        btn.setAllCaps(false);
        btn.setTextColor(bgColor == COL_ACCENT ? Color.BLACK : COL_TEXT);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setPadding(16, 4, 16, 4);
        btn.setMinimumHeight(0);
        btn.setMinHeight(0);
        btn.setMinimumWidth(0);
        btn.setMinWidth(0);
        btn.setBackground(roundBgWithStroke(bgColor, COL_BORDER, 16f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.leftMargin = 5;
        lp.rightMargin = 5;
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

    private static GradientDrawable roundBgWithStroke(int color, int strokeColor, float radiusPx) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setStroke(2, strokeColor);
        d.setCornerRadius(radiusPx);
        return d;
    }
}
