package com.personal.gamelauncher

import com.personal.gamelauncher.bridge.PcRuntimeLauncher
import com.personal.gamelauncher.data.GameConfigEntity
import com.personal.gamelauncher.data.GameEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PcRuntimeIntentTest {
    @Test
    fun buildsAllSpecSection62ExtrasAndUris() {
        val game = GameEntity(
            id = "game-123",
            title = "Sample Unity",
            engine = "UNITY_IL2CPP",
            rootDir = "/storage/emulated/0/Games/sample",
            executablePath = "/storage/emulated/0/Games/sample/Sample.exe",
            saveBackupDir = "/tmp/backups"
        )
        val cfg = GameConfigEntity(
            gameId = game.id,
            resolution = "1600x900",
            graphicsDriver = "turnip",
            dxWrapper = "dxvk",
            dxvkVersion = "1.10.3",
            box64Preset = "UNITY_IL2CPP",
            execArgs = "-force-gfx-direct",
            forceFullscreen = true,
            extraEnvVarsJson = "{\"TU_DEBUG\":\"noconform\"}",
            fpsLimit = 60,
            hudMode = 1
        )

        val payload = PcRuntimeLauncher.buildPayload(game, cfg, "sess-456")
        assertEquals(PcRuntimeLauncher.ACTION_LAUNCH_GAME, payload.action)
        assertEquals(PcRuntimeLauncher.PC_RUNTIME_PACKAGE, payload.targetPackage)
        assertEquals(PcRuntimeLauncher.PC_RUNTIME_LAUNCH_ACTIVITY, payload.targetClass)
        assertEquals("game-123", payload.extras["game_id"])
        assertEquals("Sample Unity", payload.extras["game_name"])
        assertEquals("UNITY_IL2CPP", payload.extras["engine_subtype"])
        assertEquals("1600x900", payload.extras["resolution"])
        assertEquals("turnip", payload.extras["graphics_driver"])
        assertEquals("dxvk", payload.extras["dx_wrapper"])
        assertEquals("1.10.3", payload.extras["dxvk_version"])
        assertEquals("UNITY_IL2CPP", payload.extras["box64_preset"])
        assertEquals("-force-gfx-direct", payload.extras["exec_args"])
        assertEquals(true, payload.extras["force_fullscreen"])
        assertEquals(60, payload.extras["fps_limit"])
        assertEquals(1, payload.extras["hud_mode"])
        assertTrue(payload.logUriString == "content://com.personal.gamelauncher.bridge/logs/sess-456")
        assertTrue(payload.saveSyncUriString == "content://com.personal.gamelauncher.bridge/saves/game-123")
    }
}
