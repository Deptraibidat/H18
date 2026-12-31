package com.personal.gamelauncher

import com.personal.gamelauncher.importer.DetectedEngine
import com.personal.gamelauncher.importer.EngineDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class EngineDetectorTest {
    @Rule
    @JvmField
    val tmp = TemporaryFolder()

    @Test
    fun detectsUnityMonoAndSkipsCrashHandlerAndReadsAppInfo() {
        val gameDir = tmp.newFolder("MyMonoGame")
        File(gameDir, "UnityPlayer.dll").writeText("dll")
        File(gameDir, "UnityCrashHandler64.exe").writeBytes(ByteArray(2048))
        val gameExe = File(gameDir, "MyMonoGame.exe").apply { writeBytes(ByteArray(1024)) }
        val dataDir = File(gameDir, "MyMonoGame_Data").apply { mkdirs() }
        File(dataDir, "app.info").writeText("CoolStudio\nMyMonoGame\n")
        File(gameDir, "MonoBleedingEdge").mkdirs()

        val result = EngineDetector.detect(gameDir)
        assertEquals(DetectedEngine.UNITY_MONO, result.engine)
        assertEquals(gameExe.absolutePath, result.executablePath)
        assertEquals("CoolStudio", result.unityCompany)
        assertEquals("MyMonoGame", result.unityProduct)
        assertFalse(result.candidateExecutables.any { it.contains("UnityCrashHandler") })
    }

    @Test
    fun detectsUnityIl2cppNested() {
        val root = tmp.newFolder("ArchiveWrap")
        val inner = File(root, "Sub").apply { mkdirs() }
        File(inner, "UnityPlayer.dll").writeText("dll")
        File(inner, "GameAssembly.dll").writeText("dll")
        val exe = File(inner, "HeroQuest.exe").apply { writeBytes(ByteArray(512)) }
        File(inner, "HeroQuest_Data").mkdirs()
        File(inner, "unins000.exe").writeBytes(ByteArray(9999))

        val result = EngineDetector.detect(root)
        assertEquals(DetectedEngine.UNITY_IL2CPP, result.engine)
        assertEquals(exe.absolutePath, result.executablePath)
    }

    @Test
    fun detectsRenpy7FromInitPyWithoutLibDir() {
        val dir = tmp.newFolder("OldRenpyGame")
        File(dir, "game").apply { mkdirs(); File(this, "archive.rpa").writeText("rpa") }
        File(dir, "renpy").apply {
            mkdirs()
            File(this, "__init__.py").writeText("version_tuple = (7, 4, 11, 2266)\n")
        }

        val result = EngineDetector.detect(dir)
        assertEquals(DetectedEngine.RENPY_7, result.engine)
        assertEquals("7.4.11", result.renpyVersion)
    }

    @Test
    fun detectsRenpy8FromLibFallback() {
        val dir = tmp.newFolder("ModernRenpyGame")
        File(dir, "game").apply { mkdirs(); File(this, "script.rpyc").writeText("rpyc") }
        File(dir, "renpy").mkdirs()
        File(dir, "lib/py3-windows-x86_64").mkdirs()

        val result = EngineDetector.detect(dir)
        assertEquals(DetectedEngine.RENPY_8, result.engine)
    }

    @Test
    fun detectsPcOtherAndIgnoresInstaller() {
        val dir = tmp.newFolder("OtherGame")
        val main = File(dir, "Play.exe").apply { writeBytes(ByteArray(1000)) }
        File(dir, "vc_redist.x64.exe").writeBytes(ByteArray(5000))

        val result = EngineDetector.detect(dir)
        assertEquals(DetectedEngine.PC_OTHER, result.engine)
        assertNotNull(result.executablePath)
        assertEquals(main.absolutePath, result.executablePath)
        assertTrue(EngineDetector.isExcludedExe("UnityCrashHandler32.exe"))
    }
}
