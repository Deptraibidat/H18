package com.personal.gamelauncher

import com.personal.gamelauncher.data.GameConfigEntity
import com.personal.gamelauncher.data.GameEntity
import com.personal.gamelauncher.updater.GameProfileSync
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class GameProfileSyncTest {
    private val sampleJson = """
        {
          "schemaVersion": 1,
          "updatedAt": "2026-12-31T21:00:00Z",
          "profiles": [
            {
              "id": "unity-mono-base",
              "name": "Unity Mono Base",
              "matchEngine": "UNITY_MONO",
              "matchTitle": "",
              "resolution": "1280x720",
              "graphicsDriver": "turnip",
              "dxWrapper": "dxvk",
              "dxvkVersion": "2.4.1",
              "box64Preset": "UNITY_MONO",
              "execArgs": "-force-gfx-direct",
              "forceFullscreen": true,
              "fpsLimit": 60,
              "hudMode": 1,
              "extraEnvVarsJson": "",
              "notes": "On dinh 60 FPS"
            },
            {
              "id": "special-title-fix",
              "name": "Special Fix",
              "matchEngine": "UNITY_IL2CPP",
              "matchTitle": "Peeping Office",
              "resolution": "1280x720",
              "graphicsDriver": "vortek",
              "dxWrapper": "dxvk",
              "dxvkVersion": "1.10.3",
              "box64Preset": "STABILITY",
              "execArgs": "-force-gfx-direct",
              "forceFullscreen": true,
              "fpsLimit": 45,
              "hudMode": 2,
              "extraEnvVarsJson": "{\"TU_DEBUG\":\"noconform\"}",
              "notes": "Fix dac biet"
            }
          ]
        }
    """.trimIndent()

    @Test
    fun parseCatalog_stripsBomAndMatchesTitleBeforeEngine() {
        val catalog = GameProfileSync.parseCatalog("\uFEFF$sampleJson")
        assertEquals(1, catalog.schemaVersion)
        assertEquals(2, catalog.profiles.size)

        val game = GameEntity(
            id = "g1",
            title = "Peeping Office Worker VH",
            engine = "UNITY_MONO",
            rootDir = "/storage/emulated/0/Games/g1",
            executablePath = "/storage/emulated/0/Games/g1/Game.exe",
            saveBackupDir = "/tmp"
        )
        val matched = GameProfileSync.findBestProfile(game, catalog.profiles)
        assertNotNull(matched)
        assertEquals("special-title-fix", matched!!.id)

        val applied = GameProfileSync.applyProfile(GameConfigEntity(gameId = "g1"), matched)
        assertEquals("vortek", applied.graphicsDriver)
        assertEquals("1.10.3", applied.dxvkVersion)
        assertEquals(45, applied.fpsLimit)
        assertEquals(2, applied.hudMode)
        assertEquals("{\"TU_DEBUG\":\"noconform\"}", applied.extraEnvVarsJson)
    }
}
