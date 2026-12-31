package com.personal.gamelauncher.bridge

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import javax.net.ssl.HttpsURLConnection

/**
 * GitHub Issues diagnostic log uploader — no 24/7 PC server needed.
 * - Zero tokens embedded in APK/source.
 * - If the user enters a personal Fine-grained PAT (stored locally on-device), posts directly via HTTPS API.
 * - Otherwise copies the diagnostic bundle to Clipboard and opens the GitHub New Issue page in browser.
 * - Redacts game title by default for privacy on public repos.
 */
object GitHubLogUploader {
    const val DEFAULT_LOG_REPO = "Deptraibidat/H18"
    private const val PREFS = "github_log_prefs"
    private const val KEY_REPO = "log_repo"
    private const val KEY_PAT = "github_pat"
    private const val KEY_REDACT = "redact_game_title"

    fun getLogRepo(context: Context): String {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_REPO, DEFAULT_LOG_REPO)
        return raw?.trim()?.removePrefix("https://github.com/")?.trim('/')
            ?.ifEmpty { DEFAULT_LOG_REPO } ?: DEFAULT_LOG_REPO
    }

    fun setLogRepo(context: Context, repo: String) {
        val cleaned = repo.trim().removePrefix("https://github.com/").trim('/')
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_REPO, cleaned.ifEmpty { DEFAULT_LOG_REPO })
            .apply()
    }

    fun getPat(context: Context): String {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_PAT, "")?.trim().orEmpty()
    }

    fun setPat(context: Context, token: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_PAT, token.trim())
            .apply()
    }

    fun isRedactGameTitle(context: Context): Boolean {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_REDACT, true)
    }

    fun setRedactGameTitle(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_REDACT, enabled)
            .apply()
    }

    fun buildApiIssuesUrl(repo: String): String {
        val clean = repo.trim().removePrefix("https://github.com/").trim('/')
        return "https://api.github.com/repos/$clean/issues"
    }

    fun buildBrowserIssueUrl(repo: String, title: String, shortSummary: String): String {
        val clean = repo.trim().removePrefix("https://github.com/").trim('/')
        val t = URLEncoder.encode(title.take(120), "UTF-8")
        val b = URLEncoder.encode(shortSummary.take(1200), "UTF-8")
        return "https://github.com/$clean/issues/new?title=$t&body=$b"
    }

    fun prepareIssueBody(
        rawBundle: String,
        gameTitle: String?,
        redactGameTitle: Boolean,
        maxChars: Int = 55000
    ): String {
        var text = rawBundle
        if (redactGameTitle && !gameTitle.isNullOrBlank()) {
            text = text.replace(gameTitle, "[REDACTED_GAME]", ignoreCase = true)
        }
        if (text.length > maxChars) {
            val headLen = 3500.coerceAtMost(maxChars / 4)
            val tailLen = (maxChars - headLen - 120).coerceAtLeast(1000)
            text = text.take(headLen) +
                "\n\n... [LOG TRUNCATED FOR GITHUB ISSUE LIMIT] ...\n\n" +
                text.takeLast(tailLen)
        }
        return "```text\n$text\n```"
    }

    fun escapeJsonString(value: String): String {
        val sb = StringBuilder(value.length + 16)
        for (c in value) {
            when (c) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                else -> if (c.code < 0x20) {
                    sb.append("\\u%04x".format(c.code))
                } else {
                    sb.append(c)
                }
            }
        }
        return sb.toString()
    }

    private fun extractHtmlUrl(json: String): String? {
        val m = Regex(""""html_url"\s*:\s*"(https://github\.com/[^"]+)"""").find(json)
        return m?.groupValues?.getOrNull(1)
    }

    suspend fun uploadAsGitHubIssue(
        repo: String,
        token: String,
        title: String,
        body: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(token.isNotBlank()) { "Chưa có GitHub token cá nhân." }
            val apiUrl = buildApiIssuesUrl(repo)
            require(apiUrl.startsWith("https://")) { "Chỉ cho phép HTTPS." }

            val json = "{\"title\":\"${escapeJsonString(title.take(120))}\",\"body\":\"${escapeJsonString(body)}\"}"
            val bytes = json.toByteArray(StandardCharsets.UTF_8)

            val conn = (URL(apiUrl).openConnection() as HttpsURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 10000
                readTimeout = 15000
                setRequestProperty("Authorization", "Bearer ${token.trim()}")
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                setRequestProperty("User-Agent", "H18-GameLauncher")
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setFixedLengthStreamingMode(bytes.size)
            }
            try {
                conn.outputStream.use { it.write(bytes) }
                val code = conn.responseCode
                val resp = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (code != HttpURLConnection.HTTP_CREATED && code != HttpURLConnection.HTTP_OK) {
                    error("GitHub API HTTP $code: ${resp.take(200)}")
                }
                extractHtmlUrl(resp) ?: "Đã tạo Issue thành công trên $repo"
            } finally {
                conn.disconnect()
            }
        }
    }

    fun openBrowserFallback(
        context: Context,
        repo: String,
        title: String,
        fullBody: String
    ): Result<String> {
        return runCatching {
            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cb.setPrimaryClip(ClipData.newPlainText("h18_diagnostic_log", fullBody))
            val note = "Log đầy đủ đã được sao chép vào Clipboard. Hãy dán (Ctrl+V / Dán) vào bên dưới rồi gửi Issue."
            val url = buildBrowserIssueUrl(repo, title, note)
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            "Đã chép log vào Clipboard và mở trang tạo Issue trên GitHub."
        }
    }
}
