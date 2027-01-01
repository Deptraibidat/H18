package com.personal.pcruntime;

import org.junit.Test;

import static org.junit.Assert.assertTrue;

public class LogBridgeFormatTest {
    @Test
    public void formatUncaughtExceptionIncludesHeaderThreadAndStackTrace() {
        NullPointerException ex = new NullPointerException("inputControlsView is null");
        String formatted = LogBridge.formatUncaughtException("main", ex);

        assertTrue(formatted.contains("FATAL:"));
        assertTrue(formatted.contains("thread main"));
        assertTrue(formatted.contains("NullPointerException: inputControlsView is null"));
        assertTrue(formatted.contains("LogBridgeFormatTest"));
    }

    @Test
    public void formatUncaughtExceptionHandlesNullsSafely() {
        String formatted = LogBridge.formatUncaughtException(null, null);

        assertTrue(formatted.contains("FATAL:"));
        assertTrue(formatted.contains("thread unknown"));
        assertTrue(formatted.contains(": null"));
    }
}
