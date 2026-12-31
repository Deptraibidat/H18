package com.personal.gamelauncher.bridge

import android.content.Context
import android.os.Build
import android.os.Environment
import android.system.Os
import android.system.OsConstants
import com.personal.gamelauncher.BuildConfig
import com.personal.gamelauncher.data.GameConfigEntity
import com.personal.gamelauncher.data.GameEntity
import com.personal.gamelauncher.data.RunSessionLogEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Local LAN-only diagnostic log uploader for debugging device crashes directly on the user's PC.
 * Strictly blocks all non-private hosts (only allows localhost, 127.0.0.1, 10.x, 192.168.x, 172.16-31.x).
 */
object LocalLogUploader {
    const val DEFAULT_SERVER_URL = "http://192.168.31.139:8765"
    private const val PREFS = "local_log_server_prefs"
    private const val KEY_URL = "server_url"
    private const val KEY_AUTO_UPLOAD = "auto_upload_on_crash"

    fun getServerUrl(context: Context): String {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_URL, DEFAULT_SERVER_URL)
        return raw?.trim()?.trimEnd('/')?.ifEmpty { DEFAULT_SERVER_URL } ?: DEFAULT_SERVER_URL
    }

    fun setServerUrl(context: Context, url: String) {
        val cleaned = url.trim().trimEnd('/').ifEmpty { DEFAULT_SERVER_URL }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_URL, cleaned)
            .apply()
    }

    fun isAutoUploadOnCrash(context: Context): Boolean {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTO_UPLOAD, false)
    }

    fun setAutoUploadOnCrash(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_AUTO_UPLOAD, enabled)
            .apply()
    }

    fun isPrivateLanHost(rawHost: String): Boolean {
        val host = rawHost.trim().lowercase(Locale.ROOT)
        if (host == "localhost" || host == "127.0.0.1") return true
        val parts = host.split('.')
        if (parts.size != 4) return false
        val nums = parts.map { it.toIntOrNull() ?: return false }
        if (nums.any { it !in 0..255 }) return false
        return when {
            nums[0] == 10 -> true
            nums[0] == 192 && nums[1] == 168 -> true
            nums[0] == 172 && nums[1] in 16..31 -> true
            else -> false
        }
    }

    private fun validateBaseUrl(baseUrl: String): String {
        val cleaned = baseUrl.trim().trimEnd('/')
        val url = URL(cleaned)
        require(url.protocol == "http" || url.protocol == "https") {
            "URL không hợp lệ (chỉ hỗ trợ http:// hoặc https://)."
        }
        require(isPrivateLanHost(url.host)) {
            "Chỉ cho phép gửi log tới máy PC trong mạng LAN nội bộ (192.168.x.x / 10.x.x.x / 172.16-31.x.x / localhost)."
        }
        return cleaned
    }

    fun buildDiagnosticBundle(
        context: Context,
        session: RunSessionLogEntity?,
        game: GameEntity?,
        config: GameConfigEntity?,
        rawLogText: String?
    ): String {
        val sb = StringBuilder(8192)
        val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US).format(Date())
        val pageSize = runCatching { Os.sysconf(OsConstants._SC_PAGESIZE) }.getOrDefault(-1L)
        val pcStatus = PcRuntimeLauncher.checkInstalled(context)
        val allFiles = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else true

        sb.appendLine("=== H18 DIAGNOSTIC LOG BUNDLE ===")
        sb.appendLine("Timestamp       : $ts")
        sb.appendLine("Device          : ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE} / ${Build.HARDWARE})")
        sb.appendLine("Android         : ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
        sb.appendLine("ABIs            : ${Build.SUPPORTED_ABIS.joinToString(",")}")
        sb.appendLine("PAGESIZE        : $pageSize")
        sb.appendLine("GameLauncher    : v${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE}, appLock=${BuildConfig.APP_LOCK_ENABLED})")
        sb.appendLine("PCRuntime       : installed=${pcStatus.installed} v${pcStatus.versionName ?: "?"} (code ${pcStatus.versionCode})")
        sb.appendLine("AllFilesAccess  : $allFiles")
        sb.appendLine()

        if (game != null) {
            val dir = File(game.rootDir)
            val exe = game.executablePath?.let { File(it) }
            sb.appendLine("--- GAME ---")
            sb.appendLine("id              : ${game.id}")
            sb.appendLine("title           : ${game.title}")
            sb.appendLine("engine          : ${game.engine}")
            sb.appendLine("rootDir         : ${game.rootDir} (exists=${dir.exists()}, isDir=${dir.isDirectory}, canRead=${dir.canRead()})")
            sb.appendLine("executablePath  : ${game.executablePath} (exists=${exe?.exists()}, isFile=${exe?.isFile}, canRead=${exe?.canRead()})")
            sb.appendLine("sourceType      : ${game.sourceType}")
            sb.appendLine()
        }

        if (config != null) {
            sb.appendLine("--- CONFIG ---")
            sb.appendLine("resolution      : ${config.resolution}")
            sb.appendLine("graphicsDriver  : ${config.graphicsDriver}")
            sb.appendLine("dxWrapper       : ${config.dxWrapper} (dxvk=${config.dxvkVersion})")
            sb.appendLine("box64Preset     : ${config.box64Preset}")
            sb.appendLine("execArgs        : ${config.execArgs}")
            sb.appendLine("forceFullscreen : ${config.forceFullscreen}")
            sb.appendLine("controlProfile  : ${config.controlProfileId}")
            sb.appendLine("extraEnvVars    : ${config.extraEnvVarsJson}")
            sb.appendLine()
        }

        if (session != null) {
            val duration = session.endedAt?.let { it - session.startedAt } ?: -1L
            sb.appendLine("--- SESSION ---")
            sb.appendLine("sessionId       : ${session.sessionId}")
            sb.appendLine("runtime         : ${session.runtime}")
            sb.appendLine("exitCode        : ${session.exitCode}")
            sb.appendLine("crashed         : ${session.crashed}")
            sb.appendLine("durationMs      : $duration")
            sb.appendLine("errorSummary    : ${session.errorSummary}")
            sb.appendLine("logFilePath     : ${session.logFilePath}")
            sb.appendLine()
        }

        sb.appendLine("--- PCRUNTIME SESSION LOG ---")
        val logContent = rawLogText?.ifBlank { null }
            ?: session?.let { File(it.logFilePath) }?.takeIf { it.isFile }?.runCatching { readText() }?.getOrNull()
            ?: "(empty)"
        sb.appendLine(logContent)
        sb.appendLine()

        sb.appendLine("--- LAUNCHER LOGCAT (tail 150) ---")
        val logcat = runCatching {
            val proc = ProcessBuilder("logcat", "-d", "-t", "150").redirectErrorStream(true).start()
            val out = proc.inputStream.bufferedReader().readText()
            proc.destroy()
            out
        }.getOrElse { "(logcat unavailable: ${it.message})" }
        sb.appendLine(logcat)
        return sb.toString()
    }

    suspend fun testConnection(baseUrl: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = validateBaseUrl(baseUrl)
            val conn = (URL("$clean/health").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 4000
                readTimeout = 4000
            }
            try {
                val code = conn.responseCode
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                if (code != HttpURLConnection.HTTP_OK) error("HTTP $code: $body")
                "Kết nối OK ($clean)"
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun uploadLog(baseUrl: String, payload: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = validateBaseUrl(baseUrl)
            val bytes = payload.toByteArray(StandardCharsets.UTF_8)
            val conn = (URL("$clean/api/logs").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 6000
                readTimeout = 8000
                setRequestProperty("Content-Type", "text/plain; charset=utf-8")
                setFixedLengthStreamingMode(bytes.size)
            }
            try {
                conn.outputStream.use { it.write(bytes) }
                val code = conn.responseCode
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                if (code != HttpURLConnection.HTTP_OK) error("HTTP $code: $body")
                "Đã gửi log (${bytes.size} bytes) lên PC!"
            } finally {
                conn.disconnect()
            }
        }
    }
}
