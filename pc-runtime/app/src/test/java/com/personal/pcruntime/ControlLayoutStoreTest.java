package com.personal.pcruntime;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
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

        String raw = ControlLayoutStore.serialize(cfg);
        ControlLayoutStore.LayoutConfig restored = ControlLayoutStore.deserialize(raw);

        assertEquals(0.75f, restored.opacity, 0.01f);
        assertEquals(ControlLayoutStore.MOUSE_ABSOLUTE, restored.mouseMode);
        assertEquals(1.6f, restored.sensitivity, 0.01f);
        assertEquals(0.25f, restored.buttons.get(0).normX, 0.001f);
        assertEquals(0.45f, restored.buttons.get(0).normY, 0.001f);
        assertEquals(1.3f, restored.buttons.get(0).scale, 0.01f);
        assertFalse(restored.buttons.get(0).visible);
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
}
