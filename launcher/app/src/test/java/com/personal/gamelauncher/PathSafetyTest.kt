package com.personal.gamelauncher

import com.personal.gamelauncher.importer.PathSafety
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PathSafetyTest {
    @Rule
    @JvmField
    val tmp = TemporaryFolder()

    @Test
    fun rejectsTraversalAndAbsolutePaths() {
        assertFalse(PathSafety.isSafeRelativePath("../evil.exe"))
        assertFalse(PathSafety.isSafeRelativePath("a/../../evil.exe"))
        assertFalse(PathSafety.isSafeRelativePath("..\\windows\\system32\\cmd.exe"))
        assertFalse(PathSafety.isSafeRelativePath("/etc/passwd"))
        assertFalse(PathSafety.isSafeRelativePath("C:\\Windows\\foo.dll"))
        assertNull(PathSafety.resolveSafeChild(tmp.root, "../escape.txt"))
    }

    @Test
    fun acceptsAndNormalizesSafePaths() {
        assertTrue(PathSafety.isSafeRelativePath("Game/Data/level0"))
        assertEquals("Game/Data/level0", PathSafety.normalizeRelativePath("./Game\\Data//level0"))
        assertNotNull(PathSafety.resolveSafeChild(tmp.root, "Game/Data/level0"))
    }
}
