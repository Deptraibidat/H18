package com.personal.pcruntime;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pure-Java layout storage/serialization for UnityControlsOverlay.
 * Supports simultaneous WASD + combined Rotate (tap=right-click, drag=camera rotate)
 * + Middle-click + Left-click, opacity, mouse mode (RELATIVE/ABSOLUTE), and sensitivity.
 */
public final class ControlLayoutStore {
    public static final String ACTION_KEY = "KEY";
    public static final String ACTION_MOUSE_LEFT = "MOUSE_LEFT";
    public static final String ACTION_MOUSE_MIDDLE = "MOUSE_MIDDLE";
    public static final String ACTION_ROTATE_RIGHT = "ROTATE_RIGHT";

    public static final String MOUSE_RELATIVE = "RELATIVE";
    public static final String MOUSE_ABSOLUTE = "ABSOLUTE";
    public static final String MOUSE_RAW_3D = "RAW_3D";

    public static final class ButtonSpec {
        public final String id;
        public final String label;
        public final String actionType;
        public final String actionValue; // XKeycode enum name for ACTION_KEY
        public float normX;              // [0..1] screen width fraction
        public float normY;              // [0..1] screen height fraction
        public float scale;              // [0.6..2.0]
        public boolean visible;

        public ButtonSpec(String id, String label, String actionType, String actionValue,
                          float normX, float normY, float scale, boolean visible) {
            this.id = id;
            this.label = label;
            this.actionType = actionType;
            this.actionValue = actionValue;
            this.normX = normX;
            this.normY = normY;
            this.scale = scale;
            this.visible = visible;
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

    private static String normalizeMouseMode(String raw) {
        if (MOUSE_ABSOLUTE.equalsIgnoreCase(raw)) return MOUSE_ABSOLUTE;
        if (MOUSE_RAW_3D.equalsIgnoreCase(raw)) return MOUSE_RAW_3D;
        return MOUSE_RELATIVE;
    }

    /** Line-oriented, escaping-safe format (no org.json dependency for JVM tests). */
    public static String serialize(LayoutConfig config) {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.US, "META|%.3f|%s|%.3f\n",
                clamp(config.opacity, 0.15f, 1.0f),
                normalizeMouseMode(config.mouseMode),
                clamp(config.sensitivity, 0.3f, 3.0f)));
        for (ButtonSpec b : config.buttons) {
            sb.append(String.format(Locale.US, "BTN|%s|%s|%s|%s|%.4f|%.4f|%.3f|%d\n",
                    clean(b.id), clean(b.label), clean(b.actionType), clean(b.actionValue),
                    clamp(b.normX, 0.02f, 0.98f),
                    clamp(b.normY, 0.05f, 0.95f),
                    clamp(b.scale, 0.6f, 2.0f),
                    b.visible ? 1 : 0));
        }
        return sb.toString();
    }

    public static LayoutConfig deserialize(String raw) {
        if (raw == null || raw.trim().isEmpty()) return defaultUnityWasdPreset();
        float opacity = 0.55f;
        String mouseMode = MOUSE_RELATIVE;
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
                    buttons.add(new ButtonSpec(
                            p[1], p[2], p[3], p[4],
                            clamp(Float.parseFloat(p[5]), 0.02f, 0.98f),
                            clamp(Float.parseFloat(p[6]), 0.05f, 0.95f),
                            clamp(Float.parseFloat(p[7]), 0.6f, 2.0f),
                            "1".equals(p[8])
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
