package com.personal.pcruntime;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Pure-Java layout storage/serialization for UnityControlsOverlay.
 * Supports keyboard keys, mouse actions, virtual analog joysticks (WASD/Arrows/Gamepad/Mouse),
 * 4-way D-Pads (WASD/Arrows/Gamepad), and virtual Xbox/XInput gamepad buttons,
 * plus per-control shape, toggle-hold mode, custom color, opacity, scale, and visibility.
 */
public final class ControlLayoutStore {
    public static final String ACTION_KEY = "KEY";
    public static final String ACTION_MOUSE_LEFT = "MOUSE_LEFT";
    public static final String ACTION_MOUSE_RIGHT = "MOUSE_RIGHT";
    public static final String ACTION_MOUSE_MIDDLE = "MOUSE_MIDDLE";
    public static final String ACTION_MOUSE_SCROLL_UP = "MOUSE_SCROLL_UP";
    public static final String ACTION_MOUSE_SCROLL_DOWN = "MOUSE_SCROLL_DOWN";
    public static final String ACTION_ROTATE_RIGHT = "ROTATE_RIGHT";
    public static final String ACTION_GAMEPAD_BTN = "GAMEPAD_BTN";
    public static final String ACTION_JOYSTICK = "JOYSTICK";
    public static final String ACTION_DPAD = "DPAD";

    public static final String STICK_WASD = "WASD";
    public static final String STICK_ARROWS = "ARROWS";
    public static final String STICK_GAMEPAD_LEFT = "GAMEPAD_LEFT";
    public static final String STICK_GAMEPAD_RIGHT = "GAMEPAD_RIGHT";
    public static final String STICK_MOUSE = "MOUSE";

    public static final String DPAD_WASD = "WASD";
    public static final String DPAD_ARROWS = "ARROWS";
    public static final String DPAD_GAMEPAD = "GAMEPAD";

    public static final String SHAPE_ROUND_RECT = "ROUND_RECT";
    public static final String SHAPE_CIRCLE = "CIRCLE";
    public static final String SHAPE_PILL = "PILL";

    public static final String MOUSE_RELATIVE = "RELATIVE";
    public static final String MOUSE_ABSOLUTE = "ABSOLUTE";
    public static final String MOUSE_RAW_3D = "RAW_3D";

    public static final float MIN_SCALE = 0.5f;
    public static final float MAX_SCALE = 2.2f;

    public static final class ButtonSpec {
        public final String id;
        public String label;
        public String actionType;
        public String actionValue;
        public float normX;      // [0..1] screen width fraction
        public float normY;      // [0..1] screen height fraction
        public float scale;      // [0.5..2.2]
        public boolean visible;
        public String shape;     // ROUND_RECT | CIRCLE | PILL
        public boolean toggleMode;
        public String colorHex;  // "" = auto color by category

        public ButtonSpec(String id, String label, String actionType, String actionValue,
                          float normX, float normY, float scale, boolean visible) {
            this(id, label, actionType, actionValue, normX, normY, scale, visible,
                    SHAPE_ROUND_RECT, false, "");
        }

        public ButtonSpec(String id, String label, String actionType, String actionValue,
                          float normX, float normY, float scale, boolean visible,
                          String shape, boolean toggleMode, String colorHex) {
            this.id = id != null ? id : "";
            this.label = label != null ? label : "";
            this.actionType = actionType != null ? actionType : ACTION_KEY;
            this.actionValue = actionValue != null ? actionValue : "";
            this.normX = clamp(normX, 0.02f, 0.98f);
            this.normY = clamp(normY, 0.05f, 0.95f);
            this.scale = clamp(scale, MIN_SCALE, MAX_SCALE);
            this.visible = visible;
            this.shape = normalizeShape(shape);
            this.toggleMode = toggleMode;
            this.colorHex = normalizeColorHex(colorHex);
        }

        public ButtonSpec copyWithOffset(String newId, float dx, float dy) {
            return new ButtonSpec(
                    newId,
                    this.label,
                    this.actionType,
                    this.actionValue,
                    clamp(this.normX + dx, 0.04f, 0.96f),
                    clamp(this.normY + dy, 0.08f, 0.92f),
                    this.scale,
                    this.visible,
                    this.shape,
                    this.toggleMode,
                    this.colorHex
            );
        }

        public boolean isStick() {
            return ACTION_JOYSTICK.equals(actionType);
        }

        public boolean isDpad() {
            return ACTION_DPAD.equals(actionType);
        }

        public boolean isGamepadAction() {
            if (ACTION_GAMEPAD_BTN.equals(actionType)) return true;
            if (ACTION_JOYSTICK.equals(actionType)) {
                return STICK_GAMEPAD_LEFT.equals(actionValue) || STICK_GAMEPAD_RIGHT.equals(actionValue);
            }
            if (ACTION_DPAD.equals(actionType)) {
                return DPAD_GAMEPAD.equals(actionValue);
            }
            return false;
        }
    }

    public static final class LayoutConfig {
        public final List<ButtonSpec> buttons;
        public float opacity;
        public String mouseMode;
        public float sensitivity;

        public LayoutConfig(List<ButtonSpec> buttons, float opacity, String mouseMode, float sensitivity) {
            this.buttons = buttons;
            this.opacity = opacity;
            this.mouseMode = mouseMode;
            this.sensitivity = sensitivity;
        }
    }

    private ControlLayoutStore() {}

    public static LayoutConfig defaultUnityWasdPreset() {
        List<ButtonSpec> list = new ArrayList<>();
        // Left cluster: WASD + Shift + Space
        list.add(new ButtonSpec("w", "W", ACTION_KEY, "KEY_W", 0.14f, 0.56f, 1.0f, true));
        list.add(new ButtonSpec("a", "A", ACTION_KEY, "KEY_A", 0.08f, 0.69f, 1.0f, true));
        list.add(new ButtonSpec("s", "S", ACTION_KEY, "KEY_S", 0.14f, 0.82f, 1.0f, true));
        list.add(new ButtonSpec("d", "D", ACTION_KEY, "KEY_D", 0.20f, 0.69f, 1.0f, true));
        list.add(new ButtonSpec("shift", "Shift", ACTION_KEY, "KEY_SHIFT_L", 0.07f, 0.84f, 0.9f, true));
        list.add(new ButtonSpec("space", "Space", ACTION_KEY, "KEY_SPACE", 0.27f, 0.84f, 1.0f, true));
        // Top/utility keys
        list.add(new ButtonSpec("esc", "Esc", ACTION_KEY, "KEY_ESC", 0.06f, 0.12f, 0.85f, true));
        list.add(new ButtonSpec("e", "E", ACTION_KEY, "KEY_E", 0.82f, 0.54f, 0.95f, true));
        // Right cluster: Combined Rotate (tap=RMB, hold+drag=camera), Middle-click, Left-click
        list.add(new ButtonSpec("rotate", "Xoay", ACTION_ROTATE_RIGHT, "", 0.86f, 0.72f, 1.15f, true));
        list.add(new ButtonSpec("middle", "Giữa", ACTION_MOUSE_MIDDLE, "", 0.76f, 0.84f, 0.9f, true));
        list.add(new ButtonSpec("left", "Trái", ACTION_MOUSE_LEFT, "", 0.92f, 0.84f, 1.0f, true));
        return new LayoutConfig(list, 0.55f, MOUSE_ABSOLUTE, 1.0f);
    }

    public static LayoutConfig defaultPointClickPreset() {
        List<ButtonSpec> list = new ArrayList<>();
        list.add(new ButtonSpec("esc", "Esc", ACTION_KEY, "KEY_ESC", 0.06f, 0.12f, 0.85f, true));
        list.add(new ButtonSpec("space", "Space", ACTION_KEY, "KEY_SPACE", 0.12f, 0.84f, 1.0f, true));
        list.add(new ButtonSpec("rotate", "Xoay", ACTION_ROTATE_RIGHT, "", 0.86f, 0.72f, 1.1f, true));
        list.add(new ButtonSpec("middle", "Giữa", ACTION_MOUSE_MIDDLE, "", 0.76f, 0.84f, 0.9f, true));
        list.add(new ButtonSpec("left", "Trái", ACTION_MOUSE_LEFT, "", 0.92f, 0.84f, 1.0f, true));
        return new LayoutConfig(list, 0.5f, MOUSE_ABSOLUTE, 1.0f);
    }

    public static LayoutConfig defaultXboxGamepadPreset() {
        List<ButtonSpec> list = new ArrayList<>();
        // Shoulders & triggers
        list.add(new ButtonSpec("lt", "LT", ACTION_GAMEPAD_BTN, "L2", 0.08f, 0.18f, 0.95f, true, SHAPE_PILL, false, "#334155"));
        list.add(new ButtonSpec("lb", "LB", ACTION_GAMEPAD_BTN, "L1", 0.08f, 0.30f, 0.95f, true, SHAPE_PILL, false, "#334155"));
        list.add(new ButtonSpec("rt", "RT", ACTION_GAMEPAD_BTN, "R2", 0.92f, 0.18f, 0.95f, true, SHAPE_PILL, false, "#334155"));
        list.add(new ButtonSpec("rb", "RB", ACTION_GAMEPAD_BTN, "R1", 0.92f, 0.30f, 0.95f, true, SHAPE_PILL, false, "#334155"));
        // Center meta buttons
        list.add(new ButtonSpec("select", "Sel", ACTION_GAMEPAD_BTN, "SELECT", 0.43f, 0.88f, 0.8f, true, SHAPE_PILL, false, "#334155"));
        list.add(new ButtonSpec("start", "Start", ACTION_GAMEPAD_BTN, "START", 0.57f, 0.88f, 0.8f, true, SHAPE_PILL, false, "#334155"));
        // Left stick & D-Pad
        list.add(new ButtonSpec("lstick", "LS", ACTION_JOYSTICK, STICK_GAMEPAD_LEFT, 0.13f, 0.58f, 1.05f, true, SHAPE_CIRCLE, false, ""));
        list.add(new ButtonSpec("dpad", "D-Pad", ACTION_DPAD, DPAD_GAMEPAD, 0.25f, 0.78f, 0.95f, true, SHAPE_ROUND_RECT, false, ""));
        list.add(new ButtonSpec("l3", "L3", ACTION_GAMEPAD_BTN, "L3", 0.21f, 0.42f, 0.75f, true, SHAPE_CIRCLE, false, "#334155"));
        // Right stick & ABXY diamond
        list.add(new ButtonSpec("rstick", "RS", ACTION_JOYSTICK, STICK_GAMEPAD_RIGHT, 0.75f, 0.78f, 0.95f, true, SHAPE_CIRCLE, false, ""));
        list.add(new ButtonSpec("r3", "R3", ACTION_GAMEPAD_BTN, "R3", 0.79f, 0.42f, 0.75f, true, SHAPE_CIRCLE, false, "#334155"));
        list.add(new ButtonSpec("btn_y", "Y", ACTION_GAMEPAD_BTN, "Y", 0.86f, 0.46f, 0.95f, true, SHAPE_CIRCLE, false, "#D97706"));
        list.add(new ButtonSpec("btn_x", "X", ACTION_GAMEPAD_BTN, "X", 0.80f, 0.58f, 0.95f, true, SHAPE_CIRCLE, false, "#0A84D6"));
        list.add(new ButtonSpec("btn_b", "B", ACTION_GAMEPAD_BTN, "B", 0.92f, 0.58f, 0.95f, true, SHAPE_CIRCLE, false, "#DC2626"));
        list.add(new ButtonSpec("btn_a", "A", ACTION_GAMEPAD_BTN, "A", 0.86f, 0.70f, 0.95f, true, SHAPE_CIRCLE, false, "#107A5C"));
        return new LayoutConfig(list, 0.6f, MOUSE_ABSOLUTE, 1.0f);
    }

    public static LayoutConfig defaultJoystickActionPreset() {
        List<ButtonSpec> list = new ArrayList<>();
        list.add(new ButtonSpec("esc", "Esc", ACTION_KEY, "KEY_ESC", 0.06f, 0.12f, 0.85f, true));
        list.add(new ButtonSpec("stick_wasd", "WASD", ACTION_JOYSTICK, STICK_WASD, 0.14f, 0.70f, 1.1f, true, SHAPE_CIRCLE, false, ""));
        list.add(new ButtonSpec("shift", "Shift", ACTION_KEY, "KEY_SHIFT_L", 0.28f, 0.82f, 0.88f, true, SHAPE_PILL, false, "#334155"));
        list.add(new ButtonSpec("e", "E", ACTION_KEY, "KEY_E", 0.80f, 0.52f, 0.95f, true, SHAPE_CIRCLE, false, "#0A84D6"));
        list.add(new ButtonSpec("space", "Space", ACTION_KEY, "KEY_SPACE", 0.91f, 0.58f, 1.0f, true, SHAPE_CIRCLE, false, "#107A5C"));
        list.add(new ButtonSpec("rotate", "Xoay", ACTION_ROTATE_RIGHT, "", 0.82f, 0.76f, 1.1f, true, SHAPE_CIRCLE, false, ""));
        list.add(new ButtonSpec("left", "Trái", ACTION_MOUSE_LEFT, "", 0.92f, 0.82f, 0.95f, true, SHAPE_CIRCLE, false, "#107A5C"));
        list.add(new ButtonSpec("right", "Phải", ACTION_MOUSE_RIGHT, "", 0.72f, 0.84f, 0.88f, true, SHAPE_CIRCLE, false, "#7C3AED"));
        return new LayoutConfig(list, 0.58f, MOUSE_ABSOLUTE, 1.0f);
    }

    public static LayoutConfig emptyCustomPreset() {
        List<ButtonSpec> list = new ArrayList<>();
        list.add(new ButtonSpec("esc", "Esc", ACTION_KEY, "KEY_ESC", 0.06f, 0.12f, 0.85f, true));
        return new LayoutConfig(list, 0.6f, MOUSE_ABSOLUTE, 1.0f);
    }

    public static boolean hasGamepadControls(LayoutConfig config) {
        if (config == null || config.buttons == null) return false;
        for (ButtonSpec b : config.buttons) {
            if (b != null && b.visible && b.isGamepadAction()) return true;
        }
        return false;
    }

    public static String generateUniqueId(LayoutConfig config, String prefix) {
        String base = (prefix == null || prefix.trim().isEmpty()) ? "btn" : prefix.trim().replaceAll("[^a-zA-Z0-9_]", "_");
        Set<String> used = new HashSet<>();
        if (config != null && config.buttons != null) {
            for (ButtonSpec b : config.buttons) {
                if (b != null && b.id != null) used.add(b.id);
            }
        }
        int idx = 1;
        while (used.contains(base + "_" + idx)) idx++;
        return base + "_" + idx;
    }

    public static String describeAction(String actionType, String actionValue) {
        if (actionType == null) return "";
        switch (actionType) {
            case ACTION_KEY:
                return "Phím " + (actionValue != null ? actionValue.replace("KEY_", "") : "");
            case ACTION_MOUSE_LEFT:
                return "Chuột trái";
            case ACTION_MOUSE_RIGHT:
                return "Chuột phải";
            case ACTION_MOUSE_MIDDLE:
                return "Chuột giữa";
            case ACTION_MOUSE_SCROLL_UP:
                return "Cuộn lên";
            case ACTION_MOUSE_SCROLL_DOWN:
                return "Cuộn xuống";
            case ACTION_ROTATE_RIGHT:
                return "Xoay Camera / Chuột phải";
            case ACTION_GAMEPAD_BTN:
                return "Tay cầm " + (actionValue != null ? actionValue : "");
            case ACTION_JOYSTICK:
                if (STICK_GAMEPAD_LEFT.equals(actionValue)) return "Cần Analog Trái";
                if (STICK_GAMEPAD_RIGHT.equals(actionValue)) return "Cần Analog Phải";
                if (STICK_ARROWS.equals(actionValue)) return "Joystick Mũi tên";
                if (STICK_MOUSE.equals(actionValue)) return "Joystick Chuột";
                return "Joystick WASD";
            case ACTION_DPAD:
                if (DPAD_GAMEPAD.equals(actionValue)) return "D-Pad Tay cầm";
                if (DPAD_ARROWS.equals(actionValue)) return "D-Pad Mũi tên";
                return "D-Pad WASD";
            default:
                return actionType;
        }
    }

    private static String normalizeMouseMode(String raw) {
        if (MOUSE_ABSOLUTE.equalsIgnoreCase(raw)) return MOUSE_ABSOLUTE;
        if (MOUSE_RAW_3D.equalsIgnoreCase(raw)) return MOUSE_RAW_3D;
        return MOUSE_RELATIVE;
    }

    public static String normalizeShape(String raw) {
        if (SHAPE_CIRCLE.equalsIgnoreCase(raw)) return SHAPE_CIRCLE;
        if (SHAPE_PILL.equalsIgnoreCase(raw)) return SHAPE_PILL;
        return SHAPE_ROUND_RECT;
    }

    public static String normalizeColorHex(String raw) {
        if (raw == null) return "";
        String trimmed = raw.trim();
        if (trimmed.matches("^#[0-9a-fA-F]{6}$")) return trimmed.toUpperCase(Locale.ROOT);
        return "";
    }

    /** Line-oriented, escaping-safe format (no org.json dependency for JVM tests). */
    public static String serialize(LayoutConfig config) {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.US, "META|%.3f|%s|%.3f\n",
                clamp(config.opacity, 0.15f, 1.0f),
                normalizeMouseMode(config.mouseMode),
                clamp(config.sensitivity, 0.3f, 3.0f)));
        for (ButtonSpec b : config.buttons) {
            sb.append(String.format(Locale.US, "BTN|%s|%s|%s|%s|%.4f|%.4f|%.3f|%d|%s|%d|%s\n",
                    clean(b.id), clean(b.label), clean(b.actionType), clean(b.actionValue),
                    clamp(b.normX, 0.02f, 0.98f),
                    clamp(b.normY, 0.05f, 0.95f),
                    clamp(b.scale, MIN_SCALE, MAX_SCALE),
                    b.visible ? 1 : 0,
                    normalizeShape(b.shape),
                    b.toggleMode ? 1 : 0,
                    normalizeColorHex(b.colorHex)));
        }
        return sb.toString();
    }

    public static LayoutConfig deserialize(String raw) {
        if (raw == null || raw.trim().isEmpty()) return defaultUnityWasdPreset();
        float opacity = 0.55f;
        String mouseMode = MOUSE_ABSOLUTE;
        float sensitivity = 1.0f;
        List<ButtonSpec> buttons = new ArrayList<>();

        for (String line : raw.split("\n")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) continue;
            String[] p = trimmed.split("\\|", -1);
            try {
                if ("META".equals(p[0]) && p.length >= 4) {
                    opacity = clamp(Float.parseFloat(p[1]), 0.15f, 1.0f);
                    mouseMode = normalizeMouseMode(p[2]);
                    sensitivity = clamp(Float.parseFloat(p[3]), 0.3f, 3.0f);
                } else if ("BTN".equals(p[0]) && p.length >= 9) {
                    String shape = p.length >= 10 ? p[9] : SHAPE_ROUND_RECT;
                    boolean toggleMode = p.length >= 11 && "1".equals(p[10]);
                    String colorHex = p.length >= 12 ? p[11] : "";
                    buttons.add(new ButtonSpec(
                            p[1], p[2], p[3], p[4],
                            clamp(Float.parseFloat(p[5]), 0.02f, 0.98f),
                            clamp(Float.parseFloat(p[6]), 0.05f, 0.95f),
                            clamp(Float.parseFloat(p[7]), MIN_SCALE, MAX_SCALE),
                            "1".equals(p[8]),
                            shape,
                            toggleMode,
                            colorHex
                    ));
                }
            } catch (NumberFormatException ignored) {}
        }

        if (buttons.isEmpty()) return defaultUnityWasdPreset();
        return new LayoutConfig(buttons, opacity, mouseMode, sensitivity);
    }

    private static String clean(String s) {
        if (s == null) return "";
        return s.replace("|", "").replace("\n", "").replace("\r", "");
    }

    private static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }
}
