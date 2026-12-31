package com.personal.gamelauncher

import com.personal.gamelauncher.security.AppLockVerifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLockVerifierTest {
    private val sampleSalt = "00112233445566778899aabbccddeeff00112233445566778899aabbccddeeff"

    @Test
    fun deriveHashIsDeterministicAndDistinctForWrongPassphrase() {
        val h1 = AppLockVerifier.deriveHashHex("Correct-Horse-123".toCharArray(), sampleSalt, 10_000)
        val h2 = AppLockVerifier.deriveHashHex("Correct-Horse-123".toCharArray(), sampleSalt, 10_000)
        val hWrong = AppLockVerifier.deriveHashHex("Wrong-Horse-123".toCharArray(), sampleSalt, 10_000)

        assertEquals(64, h1.length)
        assertTrue(AppLockVerifier.constantTimeEquals(h1, h2))
        assertFalse(AppLockVerifier.constantTimeEquals(h1, hWrong))
        assertFalse(AppLockVerifier.constantTimeEquals(h1, "short"))
    }

    @Test
    fun lockoutBackoffEscalatesCorrectly() {
        assertEquals(0L, AppLockVerifier.lockoutDurationMs(0))
        assertEquals(0L, AppLockVerifier.lockoutDurationMs(4))
        assertEquals(30_000L, AppLockVerifier.lockoutDurationMs(5))
        assertEquals(60_000L, AppLockVerifier.lockoutDurationMs(6))
        assertEquals(300_000L, AppLockVerifier.lockoutDurationMs(7))
        assertEquals(300_000L, AppLockVerifier.lockoutDurationMs(15))
        assertEquals(5_000L, AppLockVerifier.remainingLockoutMs(10_000L, 5_000L))
        assertEquals(0L, AppLockVerifier.remainingLockoutMs(5_000L, 10_000L))
    }
}
