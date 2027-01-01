package com.personal.gamelauncher.bridge

import android.content.Context
import android.os.Build
import com.personal.gamelauncher.BuildConfig
import com.personal.gamelauncher.data.GameConfigEntity
import com.personal.gamelauncher.data.GameEntity
import com.personal.gamelauncher.data.RunSessionLogEntity
import com.personal.gamelauncher.importer.NomediaHelper
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Option A direct-reading log bridge for H18 MCP debugging (`h18-debug-mcp`).
 * - Mirrors full, untruncated session diagnostic bundles into `/storage/emulated/0/Documents/H18Logs`
 *   so ADB (`h18-debug-mcp`) can inspect them directly without uploading to GitHub.
 * - Exposes a lightweight, read-only, LAN-only HTTP server on port 8766 (`H18DebugHttpServer`)
 *   for wireless MCP reads on the same Wi-Fi network.
 */
object McpLogBridge {
    const val DEFAULT_LAN_PORT = 8766
    const val MAX_MIRRORED_FILES = 30
    const val INDEX_FILE_NAME = "index.json"
    const val LATEST_FILE_NAME = "latest.log"

    private const val PREFS = "h18_mcp_log_prefs"
    private const val KEY_MIRROR_ENABLED = "mirror_enabled"
    private const val KEY_LAN_SERVER_ENABLED = "lan_server_enabled"
    private const val KEY_LAN_PORT = "lan_port"

    private val lock = Any()

    data class MirrorIndexEntry(
        val sessionId: String,
        val fileName: String,
        val gameId: String,
        val gameTitle: String,
        val engine: String,
        val startedAt: Long,
        val endedAt: Long?,
        val durationMs: Long,
        val exitCode: Int?,
        val crashed: Boolean,
        val errorSummary: String?,
        val sizeBytes: Long
    )

    fun defaultMirrorDir(): File = File("/storage/emulated/0/Documents/H18Logs")

    fun isMirrorEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_MIRROR_ENABLED, true)

    fun setMirrorEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_MIRROR_ENABLED, enabled)
            .apply()
    }

    fun isLanServerEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_LAN_SERVER_ENABLED, true)

    fun setLanServerEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_LAN_SERVER_ENABLED, enabled)
            .apply()
    }

    fun getLanPort(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY_LAN_PORT, DEFAULT_LAN_PORT)
            .takeIf { it in 1024..65535 } ?: DEFAULT_LAN_PORT

    fun sanitizeSessionId(raw: String): String {
        val cleaned = raw.trim()
            .replace("..", "_")
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .trim('_')
        return cleaned.ifEmpty { "session" }
    }

    fun isPrivateClientAddress(addr: InetAddress?): Boolean {
        if (addr == null) return false
        if (addr.isLoopbackAddress) return true
        if (addr is Inet4Address) {
            val b = addr.address
            val b0 = b[0].toInt() and 0xFF
            val b1 = b[1].toInt() and 0xFF
            return when {
                b0 == 10 -> true
                b0 == 192 && b1 == 168 -> true
                b0 == 172 && b1 in 16..31 -> true
                b0 == 169 && b1 == 254 -> true
                else -> false
            }
        }
        if (addr is Inet6Address) {
            if (addr.isLinkLocalAddress || addr.isSiteLocalAddress) return true
            val firstByte = addr.address[0].toInt() and 0xFF
            if ((firstByte and 0xFE) == 0xFC) return true // fc00::/7 ULA
        }
        return false
    }

    fun getLocalLanIpAddress(): String? {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            var fallback: String? = null
            while (interfaces.hasMoreElements()) {
                val nif = interfaces.nextElement()
                if (!nif.isUp || nif.isLoopback) continue
                val addrs = nif.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress && isPrivateClientAddress(addr)) {
                        val ip = addr.hostAddress ?: continue
                        if (nif.name.startsWith("wlan") || ip.startsWith("192.168.")) return ip
                        if (fallback == null) fallback = ip
                    }
                }
            }
            fallback
        }.getOrNull()
    }

    fun exportSessionMirror(
        context: Context,
        session: RunSessionLogEntity,
        game: GameEntity?,
        config: GameConfigEntity?,
        rawLogText: String? = null,
        mirrorDir: File = defaultMirrorDir()
    ): Result<File> = runCatching {
        val bundle = LocalLogUploader.buildDiagnosticBundle(context, session, game, config, rawLogText)
        writeMirrorEntry(
            mirrorDir = mirrorDir,
            session = session,
            game = game,
            bundleText = bundle
        )
    }

    fun syncRecentSessions(
        context: Context,
        sessions: List<RunSessionLogEntity>,
        gamesMap: Map<String, GameEntity>,
        configsMap: Map<String, GameConfigEntity>,
        maxSync: Int = 15,
        mirrorDir: File = defaultMirrorDir()
    ): Result<Int> = runCatching {
        var exported = 0
        val targets = sessions
            .sortedByDescending { it.startedAt }
            .take(maxSync)
        for (session in targets) {
            val existing = findLogFileForSession(mirrorDir, session.sessionId)
            if (existing != null && existing.isFile && existing.length() > 0L) {
                continue
            }
            val game = gamesMap[session.gameId]
            val cfg = configsMap[session.gameId]
            val bundle = LocalLogUploader.buildDiagnosticBundle(context, session, game, cfg, null)
            writeMirrorEntry(mirrorDir, session, game, bundle)
            exported++
        }
        // Ensure directory and index exist even if all sessions were already mirrored.
        synchronized(lock) {
            if (!mirrorDir.isDirectory) mirrorDir.mkdirs()
            NomediaHelper.ensureNomedia(mirrorDir)
            val indexFile = File(mirrorDir, INDEX_FILE_NAME)
            if (!indexFile.isFile) {
                indexFile.writeText("[]\n", StandardCharsets.UTF_8)
            }
        }
        exported
    }

    internal fun writeMirrorEntry(
        mirrorDir: File,
        session: RunSessionLogEntity,
        game: GameEntity?,
        bundleText: String
    ): File = synchronized(lock) {
        if (!mirrorDir.isDirectory && !mirrorDir.mkdirs()) {
            throw IllegalStateException("Không tạo được thư mục log MCP: ${mirrorDir.absolutePath}")
        }
        NomediaHelper.ensureNomedia(mirrorDir)

        val safeSid = sanitizeSessionId(session.sessionId)
        val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(session.startedAt))
        val targetFileName = "${ts}_${safeSid}.log"
        val targetFile = File(mirrorDir, targetFileName)

        // Remove any previous copy for the same sessionId before rewriting.
        mirrorDir.listFiles()?.forEach { f ->
            if (f.isFile && f.name.endsWith("_${safeSid}.log") && f.name != targetFileName) {
                f.delete()
            }
        }

        val bytes = bundleText.toByteArray(StandardCharsets.UTF_8)
        targetFile.writeBytes(bytes)

        // Always update latest.log to the newest session by startedAt.
        val latestFile = File(mirrorDir, LATEST_FILE_NAME)
        val existingEntries = readIndexEntries(mirrorDir).toMutableList()
        existingEntries.removeAll { it.sessionId == session.sessionId || it.fileName == targetFileName }

        val durationMs = session.endedAt?.let { (it - session.startedAt).coerceAtLeast(0L) } ?: -1L
        val newEntry = MirrorIndexEntry(
            sessionId = session.sessionId,
            fileName = targetFileName,
            gameId = session.gameId,
            gameTitle = game?.title ?: session.gameId,
            engine = game?.engine ?: "UNKNOWN",
            startedAt = session.startedAt,
            endedAt = session.endedAt,
            durationMs = durationMs,
            exitCode = session.exitCode,
            crashed = session.crashed,
            errorSummary = session.errorSummary,
            sizeBytes = bytes.size.toLong()
        )
        existingEntries.add(newEntry)
        val sorted = existingEntries
            .sortedByDescending { it.startedAt }
            .take(MAX_MIRRORED_FILES)

        if (sorted.firstOrNull()?.sessionId == session.sessionId) {
            latestFile.writeBytes(bytes)
        }

        val keepNames = sorted.map { it.fileName }.toSet() + setOf(LATEST_FILE_NAME, INDEX_FILE_NAME, ".nomedia")
        mirrorDir.listFiles()?.forEach { f ->
            if (f.isFile && f.name.endsWith(".log") && f.name !in keepNames) {
                f.delete()
            }
        }

        writeIndexEntries(mirrorDir, sorted)
        targetFile
    }

    fun findLogFileForSession(mirrorDir: File, sessionId: String): File? {
        if (!mirrorDir.isDirectory) return null
        val raw = sessionId.trim()
        if (raw.isEmpty() || raw.equals("latest", ignoreCase = true)) {
            val latest = File(mirrorDir, LATEST_FILE_NAME)
            if (latest.isFile) return latest
            return mirrorDir.listFiles()
                ?.filter { it.isFile && it.name.endsWith(".log") && it.name != LATEST_FILE_NAME }
                ?.maxByOrNull { it.lastModified() }
        }
        val safeSid = sanitizeSessionId(raw)
        val entry = readIndexEntries(mirrorDir).firstOrNull {
            it.sessionId == raw || sanitizeSessionId(it.sessionId) == safeSid || it.fileName == raw
        }
        if (entry != null) {
            val f = File(mirrorDir, entry.fileName)
            if (f.isFile && f.parentFile?.canonicalPath == mirrorDir.canonicalPath) return f
        }
        return mirrorDir.listFiles()?.firstOrNull {
            it.isFile && it.name.endsWith(".log") && it.name != LATEST_FILE_NAME &&
                (it.name == safeSid || it.name.endsWith("_${safeSid}.log"))
        }
    }

    fun readIndexJson(mirrorDir: File): String {
        val f = File(mirrorDir, INDEX_FILE_NAME)
        return if (f.isFile) f.readText(StandardCharsets.UTF_8) else "[]"
    }

    internal fun readIndexEntries(mirrorDir: File): List<MirrorIndexEntry> {
        val text = readIndexJson(mirrorDir).trim()
        if (text.isEmpty() || text == "[]") return emptyList()
        val result = ArrayList<MirrorIndexEntry>()
        val objPattern = Regex("\\{([^{}]*)\\}")
        for (match in objPattern.findAll(text)) {
            val body = match.groupValues[1]
            val map = parseFlatJsonObject(body)
            val sid = map["sessionId"] as? String ?: continue
            val fn = map["fileName"] as? String ?: continue
            result.add(
                MirrorIndexEntry(
                    sessionId = sid,
                    fileName = fn,
                    gameId = map["gameId"] as? String ?: "",
                    gameTitle = map["gameTitle"] as? String ?: "",
                    engine = map["engine"] as? String ?: "UNKNOWN",
                    startedAt = (map["startedAt"] as? Number)?.toLong() ?: 0L,
                    endedAt = (map["endedAt"] as? Number)?.toLong(),
                    durationMs = (map["durationMs"] as? Number)?.toLong() ?: -1L,
                    exitCode = (map["exitCode"] as? Number)?.toInt(),
                    crashed = (map["crashed"] as? Boolean) ?: false,
                    errorSummary = map["errorSummary"] as? String,
                    sizeBytes = (map["sizeBytes"] as? Number)?.toLong() ?: 0L
                )
            )
        }
        return result
    }

    private fun writeIndexEntries(mirrorDir: File, entries: List<MirrorIndexEntry>) {
        val sb = StringBuilder()
        sb.append("[\n")
        entries.forEachIndexed { idx, e ->
            sb.append("  {")
            sb.append("\"sessionId\":").append(jsonString(e.sessionId)).append(',')
            sb.append("\"fileName\":").append(jsonString(e.fileName)).append(',')
            sb.append("\"gameId\":").append(jsonString(e.gameId)).append(',')
            sb.append("\"gameTitle\":").append(jsonString(e.gameTitle)).append(',')
            sb.append("\"engine\":").append(jsonString(e.engine)).append(',')
            sb.append("\"startedAt\":").append(e.startedAt).append(',')
            sb.append("\"endedAt\":").append(e.endedAt ?: "null").append(',')
            sb.append("\"durationMs\":").append(e.durationMs).append(',')
            sb.append("\"exitCode\":").append(e.exitCode ?: "null").append(',')
            sb.append("\"crashed\":").append(e.crashed).append(',')
            sb.append("\"errorSummary\":").append(e.errorSummary?.let { jsonString(it) } ?: "null").append(',')
            sb.append("\"sizeBytes\":").append(e.sizeBytes)
            sb.append("}")
            if (idx < entries.lastIndex) sb.append(',')
            sb.append('\n')
        }
        sb.append("]\n")
        File(mirrorDir, INDEX_FILE_NAME).writeText(sb.toString(), StandardCharsets.UTF_8)
    }

    internal fun jsonString(value: String): String {
        val sb = StringBuilder(value.length + 2)
        sb.append('"')
        for (c in value) {
            when (c) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (c.code < 0x20) {
                    sb.append(String.format(Locale.US, "\\u%04x", c.code))
                } else {
                    sb.append(c)
                }
            }
        }
        sb.append('"')
        return sb.toString()
    }

    private val FLAT_KV_PATTERN = Regex(
        "\"([^\"]+)\"\\s*:\\s*(?:\"((?:\\\\.|[^\"])*)\"|(-?\\d+)|(true|false|null))"
    )

    private fun parseFlatJsonObject(body: String): Map<String, Any?> {
        val map = LinkedHashMap<String, Any?>()
        for (m in FLAT_KV_PATTERN.findAll(body)) {
            val key = m.groupValues[1]
            val value: Any? = when {
                m.groups[2] != null -> unescapeJson(m.groupValues[2])
                m.groups[3] != null -> m.groupValues[3].toLongOrNull()
                else -> when (m.groupValues[4]) {
                    "true" -> true
                    "false" -> false
                    else -> null
                }
            }
            map[key] = value
        }
        return map
    }

    private fun unescapeJson(raw: String): String {
        val sb = StringBuilder(raw.length)
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            if (c == '\\' && i + 1 < raw.length) {
                val n = raw[i + 1]
                when (n) {
                    '"' -> { sb.append('"'); i += 2 }
                    '\\' -> { sb.append('\\'); i += 2 }
                    'b' -> { sb.append('\b'); i += 2 }
                    'f' -> { sb.append('\u000C'); i += 2 }
                    'n' -> { sb.append('\n'); i += 2 }
                    'r' -> { sb.append('\r'); i += 2 }
                    't' -> { sb.append('\t'); i += 2 }
                    'u' -> if (i + 5 < raw.length) {
                        val code = raw.substring(i + 2, i + 6).toIntOrNull(16)
                        if (code != null) {
                            sb.append(code.toChar())
                            i += 6
                        } else {
                            sb.append(c); i++
                        }
                    } else {
                        sb.append(c); i++
                    }
                    else -> { sb.append(n); i += 2 }
                }
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }
}

/**
 * Lightweight, strictly read-only, private-LAN-only HTTP server for Option A MCP log reading.
 * Serves:
 *   GET /health
 *   GET /api/sessions
 *   GET /api/latest
 *   GET /api/sessions/<sessionId>/log
 */
object H18DebugHttpServer {
    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null
    private val workerPool = Executors.newCachedThreadPool { r ->
        Thread(r, "h18-mcp-http").apply { isDaemon = true }
    }

    @Volatile
    private var currentPort: Int = -1

    fun isRunning(): Boolean = running.get() && serverSocket?.isClosed == false

    fun boundPort(): Int = if (isRunning()) currentPort else -1

    @Synchronized
    fun start(
        context: Context,
        port: Int = McpLogBridge.getLanPort(context),
        mirrorDir: File = McpLogBridge.defaultMirrorDir()
    ): Result<Int> {
        val appCtx = context.applicationContext
        return start(port, mirrorDir) {
            val pc = PcRuntimeLauncher.checkInstalled(appCtx)
            val count = McpLogBridge.readIndexEntries(mirrorDir).size
            mapOf(
                "ok" to true,
                "app" to "H18 Player",
                "version" to BuildConfig.VERSION_NAME,
                "versionCode" to BuildConfig.VERSION_CODE,
                "device" to "${Build.MANUFACTURER} ${Build.MODEL}",
                "pcRuntimeInstalled" to pc.installed,
                "pcRuntimeVersion" to pc.versionName,
                "pcRuntimeCode" to pc.versionCode,
                "mirrorDir" to mirrorDir.absolutePath,
                "port" to boundPort(),
                "sessionsCount" to count
            )
        }
    }

    @Synchronized
    internal fun start(
        port: Int,
        mirrorDir: File,
        healthInfoProvider: () -> Map<String, Any?>
    ): Result<Int> = runCatching {
        if (isRunning()) return@runCatching currentPort
        val ss = ServerSocket(port)
        ss.reuseAddress = true
        serverSocket = ss
        currentPort = ss.localPort
        running.set(true)

        val thread = Thread({
            while (running.get() && !ss.isClosed) {
                try {
                    val client = ss.accept()
                    workerPool.execute { handleClient(client, mirrorDir, healthInfoProvider) }
                } catch (_: Throwable) {
                    if (!running.get()) break
                }
            }
        }, "h18-mcp-http-accept").apply { isDaemon = true }
        acceptThread = thread
        thread.start()
        currentPort
    }

    @Synchronized
    fun stop() {
        running.set(false)
        currentPort = -1
        runCatching { serverSocket?.close() }
        serverSocket = null
        acceptThread = null
    }

    private fun handleClient(
        socket: Socket,
        mirrorDir: File,
        healthInfoProvider: () -> Map<String, Any?>
    ) {
        socket.use { s ->
            runCatching {
                s.soTimeout = 5000
                if (!McpLogBridge.isPrivateClientAddress(s.inetAddress)) {
                    writeResponse(s, 403, "Forbidden", "text/plain; charset=utf-8", "LAN/loopback only\n")
                    return
                }
                val reader = BufferedReader(InputStreamReader(s.getInputStream(), StandardCharsets.US_ASCII))
                val requestLine = reader.readLine() ?: return
                // Drain remaining headers.
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) break
                }
                val parts = requestLine.split(' ')
                if (parts.size < 2) {
                    writeResponse(s, 400, "Bad Request", "text/plain; charset=utf-8", "Bad request\n")
                    return
                }
                val method = parts[0].uppercase(Locale.ROOT)
                val rawPath = parts[1].substringBefore('?')
                if (method != "GET") {
                    writeResponse(s, 405, "Method Not Allowed", "text/plain; charset=utf-8", "Read-only GET API\n")
                    return
                }

                when {
                    rawPath == "/health" -> {
                        val json = mapToJson(healthInfoProvider())
                        writeResponse(s, 200, "OK", "application/json; charset=utf-8", json)
                    }
                    rawPath == "/api/sessions" -> {
                        val json = McpLogBridge.readIndexJson(mirrorDir)
                        writeResponse(s, 200, "OK", "application/json; charset=utf-8", json)
                    }
                    rawPath == "/api/latest" -> {
                        val latest = McpLogBridge.findLogFileForSession(mirrorDir, "latest")
                        if (latest == null || !latest.isFile) {
                            writeResponse(s, 404, "Not Found", "text/plain; charset=utf-8", "No mirrored log yet\n")
                        } else {
                            writeResponseBytes(s, 200, "OK", "text/plain; charset=utf-8", latest.readBytes())
                        }
                    }
                    rawPath.startsWith("/api/sessions/") && rawPath.endsWith("/log") -> {
                        val sid = rawPath.removePrefix("/api/sessions/").removeSuffix("/log")
                        val file = McpLogBridge.findLogFileForSession(mirrorDir, sid)
                        if (file == null || !file.isFile) {
                            writeResponse(s, 404, "Not Found", "text/plain; charset=utf-8", "Session log not found\n")
                        } else {
                            writeResponseBytes(s, 200, "OK", "text/plain; charset=utf-8", file.readBytes())
                        }
                    }
                    else -> {
                        writeResponse(s, 404, "Not Found", "text/plain; charset=utf-8", "Unknown endpoint\n")
                    }
                }
            }
        }
    }

    private fun mapToJson(map: Map<String, Any?>): String {
        val sb = StringBuilder("{")
        var first = true
        for ((k, v) in map) {
            if (!first) sb.append(',')
            first = false
            sb.append(McpLogBridge.jsonString(k)).append(':')
            when (v) {
                null -> sb.append("null")
                is Boolean, is Number -> sb.append(v.toString())
                else -> sb.append(McpLogBridge.jsonString(v.toString()))
            }
        }
        sb.append('}')
        return sb.toString()
    }

    private fun writeResponse(socket: Socket, code: Int, reason: String, contentType: String, body: String) {
        writeResponseBytes(socket, code, reason, contentType, body.toByteArray(StandardCharsets.UTF_8))
    }

    private fun writeResponseBytes(socket: Socket, code: Int, reason: String, contentType: String, body: ByteArray) {
        val out = socket.getOutputStream()
        val header = buildString {
            append("HTTP/1.1 ").append(code).append(' ').append(reason).append("\r\n")
            append("Content-Type: ").append(contentType).append("\r\n")
            append("Content-Length: ").append(body.size).append("\r\n")
            append("Connection: close\r\n")
            append("Cache-Control: no-store\r\n\r\n")
        }
        out.write(header.toByteArray(StandardCharsets.US_ASCII))
        out.write(body)
        out.flush()
    }
}
