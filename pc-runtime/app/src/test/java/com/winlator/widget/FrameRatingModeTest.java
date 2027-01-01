package com.winlator.widget;

import org.junit.Test;

import static org.junit.Assert.*;

public class FrameRatingModeTest {

    @Test
    public void nextModeCyclesDisabledSimpleFullDisabled() {
        assertEquals(FrameRating.Mode.SIMPLE, FrameRating.nextMode(FrameRating.Mode.DISABLED));
        assertEquals(FrameRating.Mode.FULL, FrameRating.nextMode(FrameRating.Mode.SIMPLE));
        assertEquals(FrameRating.Mode.DISABLED, FrameRating.nextMode(FrameRating.Mode.FULL));
        assertEquals(FrameRating.Mode.SIMPLE, FrameRating.nextMode(null));
    }

    @Test
    public void fromOrdinalSafeClampsOutOfRangeValues() {
        assertEquals(FrameRating.Mode.DISABLED, FrameRating.fromOrdinalSafe(0));
        assertEquals(FrameRating.Mode.SIMPLE, FrameRating.fromOrdinalSafe(1));
        assertEquals(FrameRating.Mode.FULL, FrameRating.fromOrdinalSafe(2));
        assertEquals(FrameRating.Mode.DISABLED, FrameRating.fromOrdinalSafe(-1));
        assertEquals(FrameRating.Mode.DISABLED, FrameRating.fromOrdinalSafe(99));
    }

    @Test
    public void formatDrawerTitleShowsModeAndLiveFps() {
        assertEquals("FPS: Tắt", FrameRating.formatDrawerTitle(FrameRating.Mode.DISABLED, 60.0f));
        assertEquals("FPS: Chỉ FPS", FrameRating.formatDrawerTitle(FrameRating.Mode.SIMPLE, 0f));
        assertEquals("FPS: 59.8 (Chỉ FPS)", FrameRating.formatDrawerTitle(FrameRating.Mode.SIMPLE, 59.84f));
        assertEquals("FPS: Đầy đủ", FrameRating.formatDrawerTitle(FrameRating.Mode.FULL, 0f));
        assertEquals("FPS: 30.0 (Đầy đủ)", FrameRating.formatDrawerTitle(FrameRating.Mode.FULL, 30.0f));
        assertEquals("FPS: Tắt", FrameRating.formatDrawerTitle(null, 42f));
    }
}
