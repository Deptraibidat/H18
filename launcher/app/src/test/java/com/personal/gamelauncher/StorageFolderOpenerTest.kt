package com.personal.gamelauncher

import com.personal.gamelauncher.bridge.StorageFolderOpener
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StorageFolderOpenerTest {
    @Test
    fun toPrimaryRelativePath_handlesRootNestedTrailingAndOutside() {
        val root = "/storage/emulated/0"
        assertEquals("", StorageFolderOpener.toPrimaryRelativePath("/storage/emulated/0", root))
        assertEquals("", StorageFolderOpener.toPrimaryRelativePath("/storage/emulated/0/", root))
        assertEquals("Games/abc-123", StorageFolderOpener.toPrimaryRelativePath("/storage/emulated/0/Games/abc-123", root))
        assertEquals("Games/abc-123", StorageFolderOpener.toPrimaryRelativePath("/storage/emulated/0/Games/abc-123/", "$root/"))
        assertNull(StorageFolderOpener.toPrimaryRelativePath("/storage/emulated/02/Games", root))
        assertNull(StorageFolderOpener.toPrimaryRelativePath("/data/data/com.personal.gamelauncher/files", root))
    }
}
