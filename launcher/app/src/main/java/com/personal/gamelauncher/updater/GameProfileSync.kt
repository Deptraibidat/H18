package com.personal.gamelauncher.updater

import android.content.Context
import com.personal.gamelauncher.data.GameConfigEntity
import com.personal.gamelauncher.data.GameEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import javax.net.ssl.HttpsURLConnection

data class GameFixProfile(
    val id: String,
    val name: String,
    val matchEngine: String,
    val matchTitle: String,
    val resolution: String,
    val graphicsDriver: String,
    val dxWrapper: String,
    val dxvkVersion: String,
    val box64Preset: String,
    val execArgs: String,
    val forceFullscreen: Boolean,
    val fpsLimit: Int,
    val hudMode: Int,
    val extraEnvVarsJson: String,
    val notes: String
)

data class GameProfileCatalog(
    val schemaVersion: Int,
    val updatedAt: String,
    val profiles: List<GameFixProfile>
)

/**
 * Syncs hot-updatable configuration bugfix profiles from GitHub Pages (never game files/ROMs).
 * Uses a self-contained pure-Kotlin JSON parser so it is fully JVM unit-testable.
 */
object GameProfileSync {
    const val PRIMARY_URL = "https://deptraibidat.github.io/H18/game-profiles.json"
    const val FALLBACK_RAW_URL = "https://raw.githubusercontent.com/Deptraibidat/H18/main/docs/game-profiles.json"
    private const val CACHE_FILE = "game-profiles.json"

    fun cacheFile(context: Context): File = File(context.filesDir, CACHE_FILE)

    fun loadCached(context: Context): GameProfileCatalog? {
        val f = cacheFile(context)
        if (!f.isFile) return null
        return runCatching { parseCatalog(f.readText(StandardCharsets.UTF_8)) }.getOrNull()
    }

    suspend fun syncFromGitHub(context: Context): Result<GameProfileCatalog> = withContext(Dispatchers.IO) {
        runCatching {
            val urls = listOf(PRIMARY_URL, FALLBACK_RAW_URL)
            var lastErr: Throwable? = null
            var body: String? = null
            for (u in urls) {
                try {
                    body = fetchHttpsText(u)
                    break
                } catch (t: Throwable) {
                    lastErr = t
                }
            }
            val json = body ?: throw (lastErr ?: IllegalStateException("Không tải được game-profiles.json"))
            val catalog = parseCatalog(json)
            cacheFile(context).writeText(json, StandardCharsets.UTF_8)
            catalog
        }
    }

    fun findBestProfile(game: GameEntity, profiles: List<GameFixProfile>): GameFixProfile? {
        if (profiles.isEmpty()) return null
        val lowerTitle = game.title.lowercase()
        val titleHit = profiles.firstOrNull {
            it.matchTitle.isNotBlank() && lowerTitle.contains(it.matchTitle.trim().lowercase())
        }
        if (titleHit != null) return titleHit
        val engineHit = profiles.firstOrNull {
            it.matchEngine.equals(game.engine, ignoreCase = true)
        }
        return engineHit ?: profiles.firstOrNull()
    }

    fun applyProfile(current: GameConfigEntity, profile: GameFixProfile): GameConfigEntity {
        return current.copy(
            resolution = profile.resolution.ifBlank { current.resolution },
            graphicsDriver = profile.graphicsDriver.ifBlank { current.graphicsDriver },
            dxWrapper = profile.dxWrapper.ifBlank { current.dxWrapper },
            dxvkVersion = profile.dxvkVersion.ifBlank { current.dxvkVersion },
            box64Preset = profile.box64Preset.ifBlank { current.box64Preset },
            execArgs = profile.execArgs,
            forceFullscreen = profile.forceFullscreen,
            fpsLimit = profile.fpsLimit.coerceIn(0, 240),
            hudMode = profile.hudMode.coerceIn(0, 2),
            extraEnvVarsJson = profile.extraEnvVarsJson.trim().ifEmpty { null }
        )
    }

    fun parseCatalog(rawJson: String): GameProfileCatalog {
        val text = rawJson.removePrefix("\uFEFF").trim()
        val root = JsonReader(text).readValue() as? Map<*, *>
            ?: error("game-profiles.json không phải object hợp lệ.")
        val schema = (root["schemaVersion"] as? Number)?.toInt() ?: 1
        val updatedAt = (root["updatedAt"] as? String).orEmpty()
        val listRaw = root["profiles"] as? List<*> ?: emptyList<Any>()
        val profiles = listRaw.mapNotNull { item ->
            val m = item as? Map<*, *> ?: return@mapNotNull null
            val id = (m["id"] as? String)?.trim().orEmpty()
            if (id.isEmpty()) return@mapNotNull null
            GameFixProfile(
                id = id,
                name = (m["name"] as? String) ?: id,
                matchEngine = (m["matchEngine"] as? String).orEmpty(),
                matchTitle = (m["matchTitle"] as? String).orEmpty(),
                resolution = (m["resolution"] as? String) ?: "1280x720",
                graphicsDriver = (m["graphicsDriver"] as? String) ?: "turnip",
                dxWrapper = (m["dxWrapper"] as? String) ?: "dxvk",
                dxvkVersion = (m["dxvkVersion"] as? String) ?: "2.4.1",
                box64Preset = (m["box64Preset"] as? String) ?: "UNITY_MONO",
                execArgs = (m["execArgs"] as? String).orEmpty(),
                forceFullscreen = (m["forceFullscreen"] as? Boolean) ?: true,
                fpsLimit = (m["fpsLimit"] as? Number)?.toInt() ?: 0,
                hudMode = (m["hudMode"] as? Number)?.toInt() ?: 0,
                extraEnvVarsJson = (m["extraEnvVarsJson"] as? String).orEmpty(),
                notes = (m["notes"] as? String).orEmpty()
            )
        }
        return GameProfileCatalog(schema, updatedAt, profiles)
    }

    private fun fetchHttpsText(initialUrl: String): String {
        var current = initialUrl
        repeat(5) {
            require(current.startsWith("https://")) { "Chỉ cho phép HTTPS." }
            val conn = (URL(current).openConnection() as HttpsURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 10000
                readTimeout = 12000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "H18-Player")
            }
            try {
                val code = conn.responseCode
                if (code in listOf(301, 302, 303, 307, 308)) {
                    val loc = conn.getHeaderField("Location") ?: error("Redirect thiếu Location")
                    current = loc
                } else {
                    if (code != HttpURLConnection.HTTP_OK) error("HTTP $code khi tải $current")
                    return conn.inputStream.use { it.readBytes().toString(StandardCharsets.UTF_8) }
                }
            } finally {
                conn.disconnect()
            }
        }
        error("Quá nhiều redirect khi tải game-profiles.json")
    }

    private class JsonReader(private val s: String) {
        private var i = 0

        fun readValue(): Any? {
            skipWs()
            if (i >= s.length) error("Unexpected EOF")
            return when (s[i]) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> readString()
                't' -> { expect("true"); true }
                'f' -> { expect("false"); false }
                'n' -> { expect("null"); null }
                else -> readNumber()
            }
        }

        private fun readObject(): Map<String, Any?> {
            i++ // {
            val map = linkedMapOf<String, Any?>()
            skipWs()
            if (i < s.length && s[i] == '}') { i++; return map }
            while (i < s.length) {
                skipWs()
                val key = readString()
                skipWs()
                require(i < s.length && s[i] == ':') { "Expected ':' at $i" }
                i++
                map[key] = readValue()
                skipWs()
                if (i < s.length && s[i] == '}') { i++; return map }
                require(i < s.length && s[i] == ',') { "Expected ',' at $i" }
                i++
            }
            error("Unterminated object")
        }

        private fun readArray(): List<Any?> {
            i++ // [
            val list = mutableListOf<Any?>()
            skipWs()
            if (i < s.length && s[i] == ']') { i++; return list }
            while (i < s.length) {
                list.add(readValue())
                skipWs()
                if (i < s.length && s[i] == ']') { i++; return list }
                require(i < s.length && s[i] == ',') { "Expected ',' at $i" }
                i++
            }
            error("Unterminated array")
        }

        private fun readString(): String {
            require(i < s.length && s[i] == '"') { "Expected '\"' at $i" }
            i++
            val sb = StringBuilder()
            while (i < s.length) {
                val c = s[i++]
                if (c == '"') return sb.toString()
                if (c == '\\' && i < s.length) {
                    when (val esc = s[i++]) {
                        '"', '\\', '/' -> sb.append(esc)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            val hex = s.substring(i, i + 4)
                            sb.append(hex.toInt(16).toChar())
                            i += 4
                        }
                        else -> sb.append(esc)
                    }
                } else sb.append(c)
            }
            error("Unterminated string")
        }

        private fun readNumber(): Number {
            val start = i
            while (i < s.length && s[i] in "0123456789+-.eE") i++
            val token = s.substring(start, i)
            return if (token.contains('.') || token.contains('e', true)) token.toDouble() else token.toLong()
        }

        private fun expect(lit: String) {
            require(s.startsWith(lit, i)) { "Expected $lit at $i" }
            i += lit.length
        }

        private fun skipWs() {
            while (i < s.length && s[i].isWhitespace()) i++
        }
    }
}
