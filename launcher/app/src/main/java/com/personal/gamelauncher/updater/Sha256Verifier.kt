package com.personal.gamelauncher.updater

import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

object Sha256Verifier {
    fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buf = ByteArray(65536)
            while (true) {
                val n = input.read(buf)
                if (n == -1) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun verifyFile(file: File, expectedSize: Long, expectedSha256: String): Boolean {
        if (!file.isFile) return false
        if (file.length() != expectedSize) return false
        val actual = computeSha256(file)
        return actual.equals(expectedSha256.trim(), ignoreCase = true)
    }
}
