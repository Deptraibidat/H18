package com.personal.gamelauncher

import com.personal.gamelauncher.updater.UpdateManifestParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateManifestParserTest {
    private val sampleHashA = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
    private val sampleHashB = "fedcba9876543210fedcba9876543210fedcba9876543210fedcba9876543210"

    private val validJson = """
        {
          "pcruntime": {
            "versionCode": 3,
            "versionName": "1.0.0",
            "url": "https://github.com/Deptraibidat/H18/releases/latest/download/PCRuntime-1.0.0.apk",
            "size": 144000000,
            "sha256": "$sampleHashA",
            "notes": "Stage 4 controls"
          },
          "launcher": {
            "versionCode": 2,
            "versionName": "1.0.0",
            "url": "https://github.com/Deptraibidat/H18/releases/latest/download/GameLauncher-1.0.0.apk",
            "size": 13000000,
            "sha256": "$sampleHashB",
            "notes": "Added updater"
          }
        }
    """.trimIndent()

    @Test
    fun parsesValidManifestAndOrdersPcRuntimeFirst() {
        val manifest = UpdateManifestParser.parse(validJson)
        val plan = UpdateManifestParser.computeUpdatePlan(manifest, installedPcRuntimeCode = 2, installedLauncherCode = 1)
        assertTrue(plan.hasUpdates)
        val steps = plan.orderedSteps()
        assertEquals(2, steps.size)
        assertEquals("pcruntime", steps[0].first)
        assertEquals("launcher", steps[1].first)
    }

    @Test
    fun returnsNoUpdatesWhenUpToDate() {
        val manifest = UpdateManifestParser.parse(validJson)
        val plan = UpdateManifestParser.computeUpdatePlan(manifest, installedPcRuntimeCode = 3, installedLauncherCode = 2)
        assertFalse(plan.hasUpdates)
        assertTrue(plan.orderedSteps().isEmpty())
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNonHttpsUrl() {
        val bad = validJson.replace("https://", "http://")
        UpdateManifestParser.parse(bad)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsBadSha256() {
        val bad = validJson.replace(sampleHashA, "not-a-hash")
        UpdateManifestParser.parse(bad)
    }

    @Test
    fun parsesManifestWithUtf8Bom() {
        val manifest = UpdateManifestParser.parse("\uFEFF$validJson")
        assertEquals(3L, manifest.pcruntime?.versionCode)
        assertEquals(2L, manifest.launcher?.versionCode)
    }
}
