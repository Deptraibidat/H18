package com.personal.gamelauncher.importer

import java.io.File

/**
 * Pure Kotlin Zip Slip / path-traversal guard shared by importer and tests.
 */
object PathSafety {
    fun normalizeRelativePath(raw: String): String? {
        if (raw.isBlank()) return null
        val unified = raw.replace('\\', '/')
        if (unified.startsWith("/")) return null
        if (unified.length >= 2 && unified[0].isLetter() && unified[1] == ':') return null

        val parts = unified.split('/')
        val clean = ArrayList<String>(parts.size)
        for (part in parts) {
            when {
                part.isEmpty() || part == "." -> continue
                part == ".." -> return null
                else -> clean.add(part)
            }
        }
        return if (clean.isEmpty()) null else clean.joinToString("/")
    }

    fun isSafeRelativePath(raw: String): Boolean = normalizeRelativePath(raw) != null

    fun resolveSafeChild(rootDir: File, relativePath: String): File? {
        val norm = normalizeRelativePath(relativePath) ?: return null
        val canonicalRoot = rootDir.canonicalFile
        val candidate = File(canonicalRoot, norm).canonicalFile
        return if (candidate.path.startsWith(canonicalRoot.path + File.separator)) {
            candidate
        } else {
            null
        }
    }
}
