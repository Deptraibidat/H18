package com.personal.gamelauncher.importer

import java.io.File
import java.util.Locale

enum class DetectedEngine(val id: String, val label: String) {
    UNITY_MONO("UNITY_MONO", "Unity (Mono)"),
    UNITY_IL2CPP("UNITY_IL2CPP", "Unity (IL2CPP)"),
    RENPY_7("RENPY_7", "Ren'Py 7"),
    RENPY_8("RENPY_8", "Ren'Py 8"),
    PC_OTHER("PC_OTHER", "PC / Khác")
}

data class DetectionResult(
    val engine: DetectedEngine,
    val gameRootDir: File,
    val executablePath: String?,
    val candidateExecutables: List<String>,
    val renpyVersion: String? = null,
    val unityCompany: String? = null,
    val unityProduct: String? = null
)

/**
 * Pure Kotlin recursive engine detector (max depth 4) following SPEC v1.1 Section 4.3:
 * - Unity: UnityPlayer.dll + <Name>_Data/, subtype Mono vs IL2CPP, exe selection excluding crash handlers.
 * - Ren'Py: game/ + renpy/, reading renpy/__init__.py version_tuple FIRST, lib/py2-* / lib/py3-* as fallback.
 */
object EngineDetector {
    private val VERSION_TUPLE_REGEX = Regex("""version_tuple\s*=\s*\(\s*(\d+)\s*,\s*(\d+)\s*(?:,\s*(\d+))?""")

    private val EXCLUDED_EXE_PREFIXES = listOf(
        "unitycrashhandler",
        "unins",
        "vc_redist",
        "vcredist",
        "dxsetup",
        "crashreport",
        "crashsender",
        "setup",
        "install"
    )

    private val EXCLUDED_EXE_EXACT = setOf(
        "config.exe",
        "launcher.exe",
        "notification_helper.exe"
    )

    fun detect(rootDir: File, maxDepth: Int = 4): DetectionResult {
        val allDirs = ArrayList<File>()
        val allExes = ArrayList<File>()
        collect(rootDir, 0, maxDepth, allDirs, allExes)

        // 1. Check Unity first (scan shallowest matching directory first)
        for (dir in allDirs) {
            val children = dir.listFiles() ?: continue
            val hasUnityPlayer = children.any { it.isFile && it.name.equals("UnityPlayer.dll", ignoreCase = true) }
            val dataDir = children.firstOrNull { it.isDirectory && it.name.endsWith("_Data", ignoreCase = true) }
            if (hasUnityPlayer && dataDir != null) {
                val hasGameAssembly = children.any { it.isFile && it.name.equals("GameAssembly.dll", ignoreCase = true) }
                val hasMonoBleeding = children.any { it.isDirectory && it.name.equals("MonoBleedingEdge", ignoreCase = true) }
                val managedDir = File(dataDir, "Managed")
                val hasManagedCSharp = File(managedDir, "Assembly-CSharp.dll").isFile

                val engine = when {
                    hasGameAssembly -> DetectedEngine.UNITY_IL2CPP
                    hasMonoBleeding || hasManagedCSharp -> DetectedEngine.UNITY_MONO
                    else -> DetectedEngine.UNITY_MONO
                }

                val baseName = dataDir.name.removeSuffix("_Data").removeSuffix("_data")
                val localExes = children.filter { it.isFile && it.name.endsWith(".exe", ignoreCase = true) }
                val filteredExes = localExes.filterNot { isExcludedExe(it.name) }
                val preferredExe = filteredExes.firstOrNull {
                    it.nameWithoutExtension.equals(baseName, ignoreCase = true)
                } ?: filteredExes.maxByOrNull { it.length() }
                    ?: localExes.firstOrNull { it.nameWithoutExtension.equals(baseName, ignoreCase = true) }
                    ?: localExes.maxByOrNull { it.length() }

                val (company, product) = readUnityAppInfo(dataDir)
                val candidates = (filteredExes.ifEmpty { localExes }).map { it.absolutePath }

                return DetectionResult(
                    engine = engine,
                    gameRootDir = dir,
                    executablePath = preferredExe?.absolutePath,
                    candidateExecutables = candidates,
                    unityCompany = company,
                    unityProduct = product
                )
            }
        }

        // 2. Check Ren'Py 7 vs 8 (version in renpy/ FIRST, lib/ fallback)
        for (dir in allDirs) {
            val gameDir = File(dir, "game")
            val renpyDir = File(dir, "renpy")
            if (gameDir.isDirectory && renpyDir.isDirectory && hasRenpyGameFiles(gameDir)) {
                val parsedVersion = readRenpyVersion(renpyDir)
                val engine = when {
                    parsedVersion != null && parsedVersion.startsWith("7.") -> DetectedEngine.RENPY_7
                    parsedVersion != null && parsedVersion.startsWith("8.") -> DetectedEngine.RENPY_8
                    hasLibPrefix(File(dir, "lib"), "py2-") -> DetectedEngine.RENPY_7
                    hasLibPrefix(File(dir, "lib"), "py3-") -> DetectedEngine.RENPY_8
                    else -> DetectedEngine.RENPY_8
                }
                val exeCandidates = (dir.listFiles() ?: emptyArray())
                    .filter { it.isFile && it.name.endsWith(".exe", ignoreCase = true) && !isExcludedExe(it.name) }
                    .map { it.absolutePath }
                return DetectionResult(
                    engine = engine,
                    gameRootDir = dir,
                    executablePath = exeCandidates.firstOrNull(),
                    candidateExecutables = exeCandidates,
                    renpyVersion = parsedVersion
                )
            }
        }

        // 3. Fallback: PC_OTHER
        val filtered = allExes.filterNot { isExcludedExe(it.name) }
        val pool = filtered.ifEmpty { allExes }
        val bestExe = pool.maxByOrNull { it.length() }
        return DetectionResult(
            engine = DetectedEngine.PC_OTHER,
            gameRootDir = bestExe?.parentFile ?: rootDir,
            executablePath = bestExe?.absolutePath,
            candidateExecutables = pool.map { it.absolutePath }
        )
    }

    fun isExcludedExe(fileName: String): Boolean {
        val lower = fileName.lowercase(Locale.ROOT)
        if (lower in EXCLUDED_EXE_EXACT) return true
        return EXCLUDED_EXE_PREFIXES.any { lower.startsWith(it) }
    }

    private fun collect(dir: File, depth: Int, maxDepth: Int, dirs: MutableList<File>, exes: MutableList<File>) {
        if (!dir.isDirectory || depth > maxDepth) return
        dirs.add(dir)
        val children = dir.listFiles() ?: return
        for (child in children) {
            if (child.isFile && child.name.endsWith(".exe", ignoreCase = true)) {
                exes.add(child)
            } else if (child.isDirectory && depth < maxDepth) {
                collect(child, depth + 1, maxDepth, dirs, exes)
            }
        }
    }

    private fun hasRenpyGameFiles(gameDir: File): Boolean {
        val files = gameDir.listFiles() ?: return false
        return files.any {
            it.isFile && (it.name.endsWith(".rpa", true) || it.name.endsWith(".rpyc", true) || it.name.endsWith(".rpy", true))
        }
    }

    private fun readRenpyVersion(renpyDir: File): String? {
        val initFile = File(renpyDir, "__init__.py")
        if (initFile.isFile) {
            val content = runCatching { initFile.readText() }.getOrNull() ?: return null
            val match = VERSION_TUPLE_REGEX.find(content)
            if (match != null) {
                val major = match.groupValues[1]
                val minor = match.groupValues[2]
                val patch = match.groupValues[3].ifEmpty { "0" }
                return "$major.$minor.$patch"
            }
        }
        return null
    }

    private fun hasLibPrefix(libDir: File, prefix: String): Boolean {
        if (!libDir.isDirectory) return false
        val children = libDir.listFiles() ?: return false
        return children.any { it.isDirectory && it.name.lowercase(Locale.ROOT).startsWith(prefix) }
    }

    private fun readUnityAppInfo(dataDir: File): Pair<String?, String?> {
        val appInfo = File(dataDir, "app.info")
        if (!appInfo.isFile) return null to null
        return runCatching {
            val lines = appInfo.readLines().map { it.trim() }.filter { it.isNotEmpty() }
            val company = lines.getOrNull(0)
            val product = lines.getOrNull(1)
            company to product
        }.getOrDefault(null to null)
    }
}
