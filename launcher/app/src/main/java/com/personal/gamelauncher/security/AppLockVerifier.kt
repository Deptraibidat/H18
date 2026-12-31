package com.personal.gamelauncher.security

import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Pure JVM-testable cryptographic helpers & brute-force lockout policy
 * for the build-time PBKDF2-HMAC-SHA256 App Lock.
 */
object AppLockVerifier {
    const val KEY_LENGTH_BITS = 256
    const val FREE_ATTEMPTS = 5

    fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim().lowercase().replace(":", "")
        require(clean.length % 2 == 0) { "Invalid hex length" }
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    fun bytesToHex(bytes: ByteArray): String =
        bytes.joinToString("") { "%02x".format(it) }

    fun deriveHashHex(passphrase: CharArray, saltHex: String, iterations: Int): String {
        require(iterations >= 10_000) { "PBKDF2 iteration count too low" }
        val copy = passphrase.copyOf()
        val spec = PBEKeySpec(copy, hexToBytes(saltHex), iterations, KEY_LENGTH_BITS)
        return try {
            val skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            bytesToHex(skf.generateSecret(spec).encoded)
        } finally {
            spec.clearPassword()
            copy.fill('\u0000')
        }
    }

    fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.isEmpty() || a.length != b.length) return false
        var diff = 0
        for (i in a.indices) {
            diff = diff or (a[i].lowercaseChar().code xor b[i].lowercaseChar().code)
        }
        return diff == 0
    }

    /**
     * Progressive lockout delay after consecutive failed attempts:
     * - 1..4 failures: 0 ms
     * - 5 failures: 30 s
     * - 6 failures: 60 s
     * - 7+ failures: 300 s
     */
    fun lockoutDurationMs(failedAttempts: Int): Long {
        return when {
            failedAttempts < FREE_ATTEMPTS -> 0L
            failedAttempts == FREE_ATTEMPTS -> 30_000L
            failedAttempts == FREE_ATTEMPTS + 1 -> 60_000L
            else -> 300_000L
        }
    }

    fun remainingLockoutMs(lockoutUntilMs: Long, nowMs: Long): Long {
        return (lockoutUntilMs - nowMs).coerceAtLeast(0L)
    }
}
