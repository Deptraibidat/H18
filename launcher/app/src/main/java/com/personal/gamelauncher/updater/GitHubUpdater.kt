package com.personal.gamelauncher.updater

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import javax.net.ssl.HttpsURLConnection

/**
 * GitHub Releases updater (SPEC v1.1 Section 13).
 * - Public repo only: ZERO tokens embedded in APK.
 * - Auto-check defaults to OFF.
 * - Verifies exact byte size and SHA-256; deletes file immediately on mismatch.
 * - Installs via PackageInstaller (system asks user confirmation; never silent).
 */
object GitHubUpdater {
    const val DEFAULT_REPO = "Deptraibidat/H18"
    private const val PREFS = "updater_prefs"
    private const val KEY_REPO = "github_repo"
    private const val KEY_AUTO_CHECK = "auto_check_updates"

    fun getRepo(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_REPO, DEFAULT_REPO)?.trim().orEmpty()
        if (raw.isEmpty() || raw.equals("HieuNgx1942/H18", ignoreCase = true)) {
            prefs.edit().putString(KEY_REPO, DEFAULT_REPO).apply()
            return DEFAULT_REPO
        }
        return raw
    }

    fun setRepo(context: Context, repo: String) {
        val cleaned = repo.trim().removePrefix("https://github.com/").trim('/')
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_REPO, cleaned.ifEmpty { DEFAULT_REPO })
            .apply()
    }

    fun isAutoCheckEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTO_CHECK, false)
    }

    fun setAutoCheckEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_AUTO_CHECK, enabled)
            .apply()
    }

    fun manifestUrlFor(repo: String): String {
        val clean = repo.trim().removePrefix("https://github.com/").trim('/')
        return "https://github.com/$clean/releases/latest/download/update.json"
    }

    suspend fun fetchManifest(repo: String): Result<UpdateManifest> = withContext(Dispatchers.IO) {
        runCatching {
            val urlStr = manifestUrlFor(repo)
            val conn = openHttpsWithRedirects(urlStr)
            try {
                val code = conn.responseCode
                if (code != HttpURLConnection.HTTP_OK) {
                    error("GitHub trả mã HTTP $code khi tải update.json")
                }
                val text = conn.inputStream.use { it.readBytes().toString(StandardCharsets.UTF_8) }
                UpdateManifestParser.parse(text)
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun downloadAndVerify(
        context: Context,
        info: ApkReleaseInfo,
        label: String,
        onProgress: (downloaded: Long, total: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(info.url.startsWith("https://")) { "Chỉ cho phép tải APK qua HTTPS." }
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val outFile = File(dir, "${label}-${info.versionName}.apk")
            if (outFile.exists()) outFile.delete()

            val conn = openHttpsWithRedirects(info.url)
            try {
                val code = conn.responseCode
                if (code != HttpURLConnection.HTTP_OK) {
                    error("Tải APK thất bại (HTTP $code)")
                }
                var downloaded = 0L
                conn.inputStream.use { input ->
                    FileOutputStream(outFile).use { output ->
                        val buf = ByteArray(65536)
                        while (true) {
                            val n = input.read(buf)
                            if (n == -1) break
                            output.write(buf, 0, n)
                            downloaded += n
                            onProgress(downloaded, info.size)
                        }
                    }
                }
            } finally {
                conn.disconnect()
            }

            if (!Sha256Verifier.verifyFile(outFile, info.size, info.sha256)) {
                outFile.delete()
                error("Kiểm tra size/SHA-256 thất bại! Đã tự động xóa file tải về.")
            }
            outFile
        }
    }

    suspend fun installApkWithPackageInstaller(context: Context, apkFile: File): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(apkFile.isFile) { "Không tìm thấy file APK để cài." }
                val installer = context.packageManager.packageInstaller
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                    setSize(apkFile.length())
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED)
                    }
                }
                val sessionId = installer.createSession(params)
                val session = installer.openSession(sessionId)
                session.use { s ->
                    s.openWrite(apkFile.name, 0, apkFile.length()).use { out ->
                        FileInputStream(apkFile).use { input ->
                            input.copyTo(out, bufferSize = 65536)
                        }
                        s.fsync(out)
                    }

                    val intent = Intent(context, InstallResultReceiver::class.java)
                    val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                    val pi = PendingIntent.getBroadcast(context, sessionId, intent, flags)
                    s.commit(pi.intentSender)
                }
            }
        }

    fun openWithSystemInstaller(context: Context, apkFile: File): Result<Unit> {
        return runCatching {
            require(apkFile.isFile) { "Không tìm thấy file APK để cài." }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    private fun openHttpsWithRedirects(initialUrl: String): HttpURLConnection {
        var current = initialUrl
        repeat(6) {
            require(current.startsWith("https://")) { "Chặn chuyển hướng không phải HTTPS: $current" }
            val conn = (URL(current).openConnection() as HttpsURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15000
                readTimeout = 30000
                setRequestProperty("Accept", "application/json, application/octet-stream")
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                if (loc.isNullOrBlank()) error("Thiếu Location header khi redirect")
                current = loc
            } else {
                return conn
            }
        }
        error("Quá nhiều lượt chuyển hướng HTTPS.")
    }
}
