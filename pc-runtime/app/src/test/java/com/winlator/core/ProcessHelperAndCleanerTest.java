package com.winlator.core;

import com.personal.pcruntime.SessionCleaner;

import org.junit.Test;

import static org.junit.Assert.*;

public class ProcessHelperAndCleanerTest {

    @Test
    public void parseProcStatLineHandlesStandardProcess() {
        ProcessHelper.PStat p = ProcessHelper.parseProcStatLine("12345 (box64) S 1000 1000 0 0");
        assertNotNull(p);
        assertEquals(12345, p.pid);
        assertEquals("box64", p.shortName);
        assertEquals(ProcessHelper.PState.SLEEPING, p.state);
        assertEquals(1000, p.parentPID);
    }

    @Test
    public void parseProcStatLineHandlesSpacesAndNestedParensInComm() {
        ProcessHelper.PStat p = ProcessHelper.parseProcStatLine("22222 (My Game (VH)) R 12345 12345 0");
        assertNotNull(p);
        assertEquals(22222, p.pid);
        assertEquals("My Game (VH)", p.shortName);
        assertEquals(ProcessHelper.PState.RUNNING, p.state);
        assertEquals(12345, p.parentPID);
    }

    @Test
    public void parseProcStatLineHandlesStoppedAndZombieStates() {
        ProcessHelper.PStat stopped = ProcessHelper.parseProcStatLine("101 (wine64) T 99 99");
        assertNotNull(stopped);
        assertEquals(ProcessHelper.PState.STOPPED, stopped.state);

        ProcessHelper.PStat zombie = ProcessHelper.parseProcStatLine("102 (services.exe) Z 99 99");
        assertNotNull(zombie);
        assertEquals(ProcessHelper.PState.ZOMBIE, zombie.state);
    }

    @Test
    public void parseProcStatLineReturnsNullOnMalformedInput() {
        assertNull(ProcessHelper.parseProcStatLine(null));
        assertNull(ProcessHelper.parseProcStatLine(""));
        assertNull(ProcessHelper.parseProcStatLine("not_a_stat_line"));
        assertNull(ProcessHelper.parseProcStatLine("123 (broken"));
        assertNull(ProcessHelper.parseProcStatLine("123 (onlyonefield) R"));
    }

    @Test
    public void isGuestProcessNameMatchesWineBox64AndExe() {
        assertTrue(ProcessHelper.isGuestProcessName("box64", "box64"));
        assertTrue(ProcessHelper.isGuestProcessName("wine64-preloader", "wine64-preloade"));
        assertTrue(ProcessHelper.isGuestProcessName("wineserver", "wineserver"));
        assertTrue(ProcessHelper.isGuestProcessName("PeepingHG2.exe", "PeepingHG2.exe"));
        assertTrue(ProcessHelper.isGuestProcessName("C:\\windows\\services.EXE", "services.exe"));
        assertTrue(ProcessHelper.isGuestProcessName("", "BOX64"));
        assertFalse(ProcessHelper.isGuestProcessName("com.h18.pcrt", "com.h18.pcrt"));
        assertFalse(ProcessHelper.isGuestProcessName("surfaceflinger", "surfaceflinger"));
    }

    @Test
    public void isResidualProcessMatchesAllRuntimeDaemons() {
        assertTrue(SessionCleaner.isResidualProcess("box64", "box64"));
        assertTrue(SessionCleaner.isResidualProcess("wineserver", "wineserver"));
        assertTrue(SessionCleaner.isResidualProcess("libpulseaudio.so", "pulseaudio"));
        assertTrue(SessionCleaner.isResidualProcess("winedevice.exe", "winedevice.exe"));
        assertTrue(SessionCleaner.isResidualProcess("", "services.exe"));
        assertFalse(SessionCleaner.isResidualProcess("com.android.systemui", "systemui"));
        assertFalse(SessionCleaner.isResidualProcess(null, null));
    }
}
