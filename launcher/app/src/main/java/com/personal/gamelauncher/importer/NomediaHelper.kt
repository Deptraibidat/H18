package com.personal.gamelauncher.importer

import java.io.File

/**
 * Ensures a .nomedia marker file exists inside imported/extracted game directories
 * so Android Gallery / MediaStore never scans thousands of game textures & audio files.
 */
object NomediaHelper {
    fun ensureNomedia(vararg dirs: File): Int {
        var created = 0
        for (dir in dirs) {
            if (!dir.isDirectory) continue
            val marker = File(dir, ".nomedia")
            if (!marker.exists()) {
                val ok = runCatching { marker.createNewFile() }.getOrDefault(false)
                if (ok) created++
            }
        }
        return created
    }
}
