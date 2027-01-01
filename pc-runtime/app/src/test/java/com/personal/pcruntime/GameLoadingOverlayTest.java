package com.personal.pcruntime;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class GameLoadingOverlayTest {
    @Test
    public void formatsElapsedTimeAsExpected() {
        assertEquals("Đã chờ 0:00", GameLoadingOverlayView.formatElapsed(-5000L));
        assertEquals("Đã chờ 0:00", GameLoadingOverlayView.formatElapsed(0L));
        assertEquals("Đã chờ 0:02", GameLoadingOverlayView.formatElapsed(2400L));
        assertEquals("Đã chờ 1:05", GameLoadingOverlayView.formatElapsed(65000L));
        assertEquals("Đã chờ 10:00", GameLoadingOverlayView.formatElapsed(600000L));
    }
}
