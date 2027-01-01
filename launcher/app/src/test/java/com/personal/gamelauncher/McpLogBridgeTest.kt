package com.personal.gamelauncher

import com.personal.gamelauncher.bridge.H18DebugHttpServer
import com.personal.gamelauncher.bridge.McpLogBridge
import com.personal.gamelauncher.data.GameEntity
import com.personal.gamelauncher.data.RunSessionLogEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import java.nio.charset.StandardCharsets

class McpLogBridgeTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun sanitizeSessionIdBlocksTraversal() {
        val sanitized = McpLogBridge.sanitizeSessionId("../../etc/passwd")
        assertFalse(sanitized.contains(".."))
        assertFalse(sanitized.contains("/"))
        assertFalse(sanitized.contains("\\"))
        assertEquals("abc-123_ok.log", McpLogBridge.sanitizeSessionId("abc-123_ok.log"))
    }

    @Test
    fun isPrivateClientAddressAllowsLanAndBlocksPublic() {
        assertTrue(McpLogBridge.isPrivateClientAddress(InetAddress.getByName("127.0.0.1")))
        assertTrue(McpLogBridge.isPrivateClientAddress(InetAddress.getByName("192.168.1.42")))
        assertTrue(McpLogBridge.isPrivateClientAddress(InetAddress.getByName("10.0.0.5")))
        assertTrue(McpLogBridge.isPrivateClientAddress(InetAddress.getByName("172.16.5.9")))
        assertTrue(McpLogBridge.isPrivateClientAddress(InetAddress.getByName("172.31.255.254")))

        assertFalse(McpLogBridge.isPrivateClientAddress(InetAddress.getByName("8.8.8.8")))
        assertFalse(McpLogBridge.isPrivateClientAddress(InetAddress.getByName("1.1.1.1")))
        assertFalse(McpLogBridge.isPrivateClientAddress(InetAddress.getByName("172.32.0.1")))
        assertFalse(McpLogBridge.isPrivateClientAddress(null))
    }

    @Test
    fun writeMirrorEntryCreatesFilesIndexAndPrunes() {
        val mirrorDir = tempFolder.newFolder("H18Logs")
        val game = GameEntity(
            id = "game-1",
            title = "Sample \"Game\"",
            engine = "UNITY_MONO",
            rootDir = "/tmp/game",
            executablePath = "/tmp/game/Game.exe",
            sourceType = "FOLDER",
            createdAt = 1000L,
            saveBackupDir = "/tmp/saves"
        )

        for (i in 1..35) {
            val s = RunSessionLogEntity(
                sessionId = "sess-$i",
                gameId = game.id,
                runtime = "PC_RUNTIME",
                startedAt = 1_700_000_000_000L + (i * 1000L),
                endedAt = 1_700_000_000_500L + (i * 1000L),
                exitCode = if (i == 35) 134 else 0,
                crashed = (i == 35),
                errorSummary = if (i == 35) "SIGABRT\ntrace" else null,
                logFilePath = "/tmp/log_$i.log"
            )
            McpLogBridge.writeMirrorEntry(mirrorDir, s, game, "LOG_BODY_$i")
        }

        val entries = McpLogBridge.readIndexEntries(mirrorDir)
        assertEquals(McpLogBridge.MAX_MIRRORED_FILES, entries.size)
        assertEquals("sess-35", entries.first().sessionId)
        assertEquals("Sample \"Game\"", entries.first().gameTitle)
        assertEquals("SIGABRT\ntrace", entries.first().errorSummary)

        val latest = File(mirrorDir, McpLogBridge.LATEST_FILE_NAME)
        assertTrue(latest.isFile)
        assertEquals("LOG_BODY_35", latest.readText(StandardCharsets.UTF_8))

        val sessionLogs = mirrorDir.listFiles()!!
            .filter { it.isFile && it.name.endsWith(".log") && it.name != McpLogBridge.LATEST_FILE_NAME }
        assertEquals(McpLogBridge.MAX_MIRRORED_FILES, sessionLogs.size)
        assertNull(McpLogBridge.findLogFileForSession(mirrorDir, "sess-1"))
        assertNotNull(McpLogBridge.findLogFileForSession(mirrorDir, "sess-35"))
    }

    @Test
    fun debugHttpServerServesReadOnlyEndpoints() {
        val mirrorDir = tempFolder.newFolder("H18LogsHttp")
        val game = GameEntity(
            id = "g1",
            title = "Test Game",
            engine = "UNITY_MONO",
            rootDir = "/tmp/g1",
            executablePath = "/tmp/g1/Test.exe",
            sourceType = "ARCHIVE_ZIP",
            createdAt = 1L,
            saveBackupDir = "/tmp/s1"
        )
        val session = RunSessionLogEntity(
            sessionId = "sid-abc",
            gameId = "g1",
            runtime = "PC_RUNTIME",
            startedAt = 1_700_000_000_000L,
            endedAt = 1_700_000_005_000L,
            exitCode = 0,
            crashed = false,
            errorSummary = null,
            logFilePath = "/tmp/sid-abc.log"
        )
        McpLogBridge.writeMirrorEntry(mirrorDir, session, game, "FULL_DIAGNOSTIC_PAYLOAD")

        val started = H18DebugHttpServer.start(0, mirrorDir) {
            mapOf("ok" to true, "app" to "H18 Player", "version" to "1.3.3")
        }
        assertTrue(started.isSuccess)
        val port = started.getOrThrow()
        try {
            val health = httpRequest("GET", "http://127.0.0.1:$port/health")
            assertEquals(200, health.first)
            assertTrue(health.second.contains("\"ok\":true"))

            val sessions = httpRequest("GET", "http://127.0.0.1:$port/api/sessions")
            assertEquals(200, sessions.first)
            assertTrue(sessions.second.contains("\"sid-abc\""))

            val latest = httpRequest("GET", "http://127.0.0.1:$port/api/latest")
            assertEquals(200, latest.first)
            assertEquals("FULL_DIAGNOSTIC_PAYLOAD", latest.second)

            val byId = httpRequest("GET", "http://127.0.0.1:$port/api/sessions/sid-abc/log")
            assertEquals(200, byId.first)
            assertEquals("FULL_DIAGNOSTIC_PAYLOAD", byId.second)

            val missing = httpRequest("GET", "http://127.0.0.1:$port/api/sessions/does-not-exist/log")
            assertEquals(404, missing.first)

            val postBlocked = httpRequest("POST", "http://127.0.0.1:$port/health")
            assertEquals(405, postBlocked.first)
        } finally {
            H18DebugHttpServer.stop()
        }
    }

    private fun httpRequest(method: String, url: String): Pair<Int, String> {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 3000
            readTimeout = 3000
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() } ?: ""
            code to body
        } finally {
            conn.disconnect()
        }
    }
}
