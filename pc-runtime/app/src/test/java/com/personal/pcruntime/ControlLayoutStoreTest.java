package com.personal.pcruntime;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

public class ControlLayoutStoreTest {
    @Test
    public void testDefaultUnityWasdContainsRequiredButtons() {
        ControlLayoutStore.LayoutConfig cfg = ControlLayoutStore.defaultUnityWasdPreset();
        assertTrue(cfg.buttons.stream().anyMatch(b -> "w".equals(b.id) && "KEY_W".equals(b.actionValue)));
        assertTrue(cfg.buttons.stream().anyMatch(b -> "a".equals(b.id) && "KEY_A".equals(b.actionValue)));
        assertTrue(cfg.buttons.stream().anyMatch(b -> "s".equals(b.id) && "KEY_S".equals(b.actionValue)));
        assertTrue(cfg.buttons.stream().anyMatch(b -> "d".equals(b.id) && "KEY_D".equals(b.actionValue)));
        assertTrue(cfg.buttons.stream().anyMatch(b -> ControlLayoutStore.ACTION_ROTATE_RIGHT.equals(b.actionType)));
        assertTrue(cfg.buttons.stream().anyMatch(b -> ControlLayoutStore.ACTION_MOUSE_MIDDLE.equals(b.actionType)));
        assertEquals(ControlLayoutStore.MOUSE_ABSOLUTE, cfg.mouseMode);
        assertFalse(ControlLayoutStore.hasGamepadControls(cfg));
    }

    @Test
    public void testSerializeDeserializeRoundTrip() {
        ControlLayoutStore.LayoutConfig cfg = ControlLayoutStore.defaultUnityWasdPreset();
        cfg.opacity = 0.75f;
        cfg.mouseMode = ControlLayoutStore.MOUSE_ABSOLUTE;
        cfg.sensitivity = 1.6f;
        cfg.buttons.get(0).normX = 0.25f;
        cfg.buttons.get(0).normY = 0.45f;
        cfg.buttons.get(0).scale = 1.3f;
        cfg.buttons.get(0).visible = false;
        cfg.buttons.get(0).shape = ControlLayoutStore.SHAPE_CIRCLE;
        cfg.buttons.get(0).toggleMode = true;
        cfg.buttons.get(0).colorHex = "#0A84D6";

        cfg.buttons.add(new ControlLayoutStore.ButtonSpec(
                "ls_1", "LS", ControlLayoutStore.ACTION_JOYSTICK, ControlLayoutStore.STICK_GAMEPAD_LEFT,
                0.2f, 0.7f, 1.2f, true, ControlLayoutStore.SHAPE_CIRCLE, false, "#107A5C"
        ));
        cfg.buttons.add(new ControlLayoutStore.ButtonSpec(
                "dpad_1", "D-Pad", ControlLayoutStore.ACTION_DPAD, ControlLayoutStore.DPAD_ARROWS,
                0.35f, 0.7f, 0.9f, true
        ));
        cfg.buttons.add(new ControlLayoutStore.ButtonSpec(
                "gp_a", "A", ControlLayoutStore.ACTION_GAMEPAD_BTN, "A",
                0.8f, 0.7f, 1.0f, true
        ));
        cfg.buttons.add(new ControlLayoutStore.ButtonSpec(
                "rmb", "Phải", ControlLayoutStore.ACTION_MOUSE_RIGHT, "",
                0.9f, 0.6f, 0.9f, true
        ));
        cfg.buttons.add(new ControlLayoutStore.ButtonSpec(
                "scr_up", "Cuộn+", ControlLayoutStore.ACTION_MOUSE_SCROLL_UP, "",
                0.9f, 0.4f, 0.8f, true
        ));
        cfg.buttons.add(new ControlLayoutStore.ButtonSpec(
                "scr_dn", "Cuộn-", ControlLayoutStore.ACTION_MOUSE_SCROLL_DOWN, "",
                0.9f, 0.5f, 0.8f, true
        ));

        String raw = ControlLayoutStore.serialize(cfg);
        ControlLayoutStore.LayoutConfig restored = ControlLayoutStore.deserialize(raw);

        assertEquals(0.75f, restored.opacity, 0.01f);
        assertEquals(ControlLayoutStore.MOUSE_ABSOLUTE, restored.mouseMode);
        assertEquals(1.6f, restored.sensitivity, 0.01f);
        assertEquals(0.25f, restored.buttons.get(0).normX, 0.001f);
        assertEquals(0.45f, restored.buttons.get(0).normY, 0.001f);
        assertEquals(1.3f, restored.buttons.get(0).scale, 0.01f);
        assertFalse(restored.buttons.get(0).visible);
        assertEquals(ControlLayoutStore.SHAPE_CIRCLE, restored.buttons.get(0).shape);
        assertTrue(restored.buttons.get(0).toggleMode);
        assertEquals("#0A84D6", restored.buttons.get(0).colorHex);
        assertTrue(ControlLayoutStore.hasGamepadControls(restored));
        assertTrue(restored.buttons.stream().anyMatch(b -> "ls_1".equals(b.id) && b.isStick()));
        assertTrue(restored.buttons.stream().anyMatch(b -> "dpad_1".equals(b.id) && b.isDpad()));
        assertTrue(restored.buttons.stream().anyMatch(b -> "rmb".equals(b.id) && ControlLayoutStore.ACTION_MOUSE_RIGHT.equals(b.actionType)));
        assertTrue(restored.buttons.stream().anyMatch(b -> "scr_up".equals(b.id) && ControlLayoutStore.ACTION_MOUSE_SCROLL_UP.equals(b.actionType)));
        assertTrue(restored.buttons.stream().anyMatch(b -> "scr_dn".equals(b.id) && ControlLayoutStore.ACTION_MOUSE_SCROLL_DOWN.equals(b.actionType)));
    }

    @Test
    public void testDeserializeLegacyNineColumnFormat() {
        String legacy = "META|0.600|RELATIVE|1.200\n"
                + "BTN|k_e|E|KEY|KEY_E|0.5000|0.5000|1.100|1\n";
        ControlLayoutStore.LayoutConfig restored = ControlLayoutStore.deserialize(legacy);
        assertEquals(1, restored.buttons.size());
        assertEquals(0.6f, restored.opacity, 0.01f);
        assertEquals(ControlLayoutStore.MOUSE_RELATIVE, restored.mouseMode);
        assertEquals(1.2f, restored.sensitivity, 0.01f);
        ControlLayoutStore.ButtonSpec b = restored.buttons.get(0);
        assertEquals("k_e", b.id);
        assertEquals("KEY_E", b.actionValue);
        assertEquals(ControlLayoutStore.SHAPE_ROUND_RECT, b.shape);
        assertFalse(b.toggleMode);
        assertEquals("", b.colorHex);
    }

    @Test
    public void testDeserializeEmptyFallsBackToDefault() {
        ControlLayoutStore.LayoutConfig cfg = ControlLayoutStore.deserialize("");
        assertFalse(cfg.buttons.isEmpty());
        assertEquals(ControlLayoutStore.MOUSE_ABSOLUTE, cfg.mouseMode);
    }

    @Test
    public void testRaw3dMouseModeRoundTrip() {
        ControlLayoutStore.LayoutConfig cfg = ControlLayoutStore.defaultUnityWasdPreset();
        cfg.mouseMode = ControlLayoutStore.MOUSE_RAW_3D;
        ControlLayoutStore.LayoutConfig restored = ControlLayoutStore.deserialize(ControlLayoutStore.serialize(cfg));
        assertEquals(ControlLayoutStore.MOUSE_RAW_3D, restored.mouseMode);
    }

    @Test
    public void testXboxGamepadAndJoystickPresets() {
        ControlLayoutStore.LayoutConfig xbox = ControlLayoutStore.defaultXboxGamepadPreset();
        assertTrue(ControlLayoutStore.hasGamepadControls(xbox));
        assertTrue(xbox.buttons.stream().anyMatch(b -> ControlLayoutStore.STICK_GAMEPAD_LEFT.equals(b.actionValue)));
        assertTrue(xbox.buttons.stream().anyMatch(b -> ControlLayoutStore.STICK_GAMEPAD_RIGHT.equals(b.actionValue)));
        assertTrue(xbox.buttons.stream().anyMatch(b -> ControlLayoutStore.ACTION_DPAD.equals(b.actionType)));
        assertTrue(xbox.buttons.stream().anyMatch(b -> "A".equals(b.actionValue)));

        ControlLayoutStore.LayoutConfig joy = ControlLayoutStore.defaultJoystickActionPreset();
        assertFalse(ControlLayoutStore.hasGamepadControls(joy));
        assertTrue(joy.buttons.stream().anyMatch(b -> ControlLayoutStore.STICK_WASD.equals(b.actionValue)));
    }

    @Test
    public void testCopyWithOffsetAndGenerateUniqueId() {
        ControlLayoutStore.LayoutConfig cfg = ControlLayoutStore.emptyCustomPreset();
        String newId = ControlLayoutStore.generateUniqueId(cfg, "btn");
        assertEquals("btn_1", newId);
        ControlLayoutStore.ButtonSpec copy = cfg.buttons.get(0).copyWithOffset(newId, 0.05f, 0.05f);
        assertNotEquals(cfg.buttons.get(0).id, copy.id);
        cfg.buttons.add(copy);
        assertEquals("btn_2", ControlLayoutStore.generateUniqueId(cfg, "btn"));
    }
}
