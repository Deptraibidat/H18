package com.personal.gamelauncher

import com.personal.gamelauncher.importer.NomediaHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class NomediaHelperTest {
    @Test
    fun ensureNomedia_createsMarkersOnceAndSkipsMissingDirs() {
        val root = Files.createTempDirectory("h18_nomedia_").toFile()
        val sub = File(root, "gameA").apply { mkdirs() }
        val missing = File(root, "doesNotExist")
        try {
            assertEquals(2, NomediaHelper.ensureNomedia(root, sub, missing))
            assertTrue(File(root, ".nomedia").isFile)
            assertTrue(File(sub, ".nomedia").isFile)
            // Idempotent second pass
            assertEquals(0, NomediaHelper.ensureNomedia(root, sub))
        } finally {
            root.deleteRecursively()
        }
    }
}
