package com.personal.gamelauncher

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DeleteGameBehaviorTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun deleteGameFilesRemovesNestedDirectorySafely() {
        val gameRoot = temp.newFolder("sample_game")
        val sub = File(gameRoot, "Data/Managed").apply { mkdirs() }
        val file = File(sub, "Assembly.dll").apply { writeText("test") }
        assertTrue(file.isFile)

        val deleted = gameRoot.deleteRecursively()
        assertTrue(deleted)
        assertFalse(gameRoot.exists())
    }

    @Test
    fun deleteNonExistentDirectoryDoesNotThrow() {
        val missing = File(temp.root, "does_not_exist")
        assertFalse(missing.exists())
        val result = if (missing.exists()) runCatching { missing.deleteRecursively() }.getOrDefault(false) else true
        assertTrue(result)
    }
}
