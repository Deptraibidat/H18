package com.personal.gamelauncher

import com.personal.gamelauncher.updater.Sha256Verifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class Sha256VerifierTest {
    @Rule
    @JvmField
    val tmp = TemporaryFolder()

    @Test
    fun verifiesKnownDigestAndSize() {
        val file: File = tmp.newFile("sample.bin")
        file.writeText("hello")
        val expectedHash = "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824"
        assertEquals(expectedHash, Sha256Verifier.computeSha256(file))
        assertTrue(Sha256Verifier.verifyFile(file, 5L, expectedHash))
        assertTrue(Sha256Verifier.verifyFile(file, 5L, expectedHash.uppercase()))
        assertFalse(Sha256Verifier.verifyFile(file, 6L, expectedHash))
        assertFalse(Sha256Verifier.verifyFile(file, 5L, "0".repeat(64)))
    }
}
