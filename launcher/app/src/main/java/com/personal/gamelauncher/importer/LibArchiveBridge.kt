package com.personal.gamelauncher.importer

interface LibArchiveCallback {
    /** Return false to abort extraction cleanly. */
    fun onProgress(bytesExtracted: Long, entriesExtracted: Int, currentEntry: String): Boolean
}

object LibArchiveBridge {
    private val loaded: Boolean = runCatching {
        System.loadLibrary("archive_jni")
        true
    }.getOrDefault(false)

    fun isAvailable(): Boolean = loaded

    fun extractArchive(
        archivePath: String,
        destDir: String,
        callback: LibArchiveCallback?
    ): Int {
        if (!loaded) return -100
        return nativeExtractArchive(archivePath, destDir, callback)
    }

    private external fun nativeExtractArchive(
        archivePath: String,
        destDir: String,
        callback: LibArchiveCallback?
    ): Int
}
