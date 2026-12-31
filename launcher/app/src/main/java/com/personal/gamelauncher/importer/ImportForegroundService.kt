package com.personal.gamelauncher.importer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.documentfile.provider.DocumentFile
import com.personal.gamelauncher.GameLauncherApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

data class ImportProgress(
    val active: Boolean = false,
    val title: String = "",
    val stage: String = "",
    val bytesExtracted: Long = 0L,
    val entriesExtracted: Int = 0,
    val currentEntry: String = "",
    val error: String? = null,
    val completedGameTitle: String? = null,
    val targetDirPath: String? = null
)

class ImportForegroundService : Service() {
    companion object {
        private const val CHANNEL_ID = "game_import_channel"
        private const val NOTIF_ID = 1001
        private const val ACTION_IMPORT_ARCHIVE = "com.personal.gamelauncher.ACTION_IMPORT_ARCHIVE"
        private const val EXTRA_ARCHIVE_URI = "archive_uri"
        private const val EXTRA_ARCHIVE_NAME = "archive_name"

        private val _progress = MutableStateFlow(ImportProgress())
        val progress: StateFlow<ImportProgress> = _progress.asStateFlow()
        private val cancelRequested = AtomicBoolean(false)

        fun startArchiveImport(context: Context, uri: Uri, displayName: String) {
            cancelRequested.set(false)
            val intent = Intent(context, ImportForegroundService::class.java).apply {
                action = ACTION_IMPORT_ARCHIVE
                putExtra(EXTRA_ARCHIVE_URI, uri)
                putExtra(EXTRA_ARCHIVE_NAME, displayName)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun requestCancel() {
            cancelRequested.set(true)
        }

        fun clearResult() {
            if (!_progress.value.active) {
                _progress.value = ImportProgress()
            }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_IMPORT_ARCHIVE) {
            @Suppress("DEPRECATION")
            val uri: Uri? = intent.getParcelableExtra(EXTRA_ARCHIVE_URI)
            val name = intent.getStringExtra(EXTRA_ARCHIVE_NAME) ?: "game.zip"
            if (uri != null) {
                val notification = buildNotification("Đang chuẩn bị nhập $name...")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
                } else {
                    startForeground(NOTIF_ID, notification)
                }
                scope.launch { runArchiveImport(uri, name) }
            }
        }
        return START_NOT_STICKY
    }

    private suspend fun runArchiveImport(uri: Uri, archiveName: String) {
        val gameId = UUID.randomUUID().toString()
        val gamesRoot = File(Environment.getExternalStorageDirectory(), "Games").apply { mkdirs() }
        val targetDir = File(gamesRoot, gameId).apply { mkdirs() }
        var tempArchive: File? = null

        try {
            if (!LibArchiveBridge.isAvailable()) {
                fail("Không tải được thư viện giải nén native (libarchive_jni.so).")
                return
            }

            _progress.value = ImportProgress(
                active = true,
                title = archiveName,
                stage = "Đang chuẩn bị file nén...",
                targetDirPath = targetDir.absolutePath
            )

            // Prefer direct POSIX path if available; otherwise stream into cache file once.
            val directPath = resolveDirectPath(uri)
            val archiveFile = if (directPath != null && File(directPath).canRead()) {
                File(directPath)
            } else {
                val cache = File(cacheDir, "import_${System.currentTimeMillis()}_$archiveName")
                tempArchive = cache
                var copied = 0L
                contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(cache).use { out ->
                        val buf = ByteArray(65536)
                        while (true) {
                            if (cancelRequested.get()) {
                                targetDir.deleteRecursively()
                                fail("Đã hủy nhập game.")
                                return
                            }
                            val n = input.read(buf)
                            if (n == -1) break
                            out.write(buf, 0, n)
                            copied += n
                            if (copied % (4 * 1024 * 1024) < 65536) {
                                _progress.value = _progress.value.copy(
                                    stage = "Đang sao chép file nén...",
                                    bytesExtracted = copied
                                )
                            }
                        }
                    }
                } ?: run {
                    fail("Không đọc được file nén đã chọn.")
                    return
                }
                cache
            }

            _progress.value = _progress.value.copy(stage = "Đang giải nén...", bytesExtracted = 0L, entriesExtracted = 0)
            updateNotification("Đang giải nén $archiveName...")

            val res = LibArchiveBridge.extractArchive(
                archiveFile.absolutePath,
                targetDir.absolutePath,
                object : LibArchiveCallback {
                    override fun onProgress(bytesExtracted: Long, entriesExtracted: Int, currentEntry: String): Boolean {
                        if (cancelRequested.get()) return false
                        _progress.value = _progress.value.copy(
                            bytesExtracted = bytesExtracted,
                            entriesExtracted = entriesExtracted,
                            currentEntry = currentEntry
                        )
                        if (entriesExtracted % 64 == 0) {
                            val mb = bytesExtracted / (1024 * 1024)
                            updateNotification("Giải nén $archiveName: $entriesExtracted mục ($mb MB)")
                        }
                        return true
                    }
                }
            )

            if (res == -2) {
                targetDir.deleteRecursively()
                fail("Đã hủy giải nén.")
                return
            }
            if (res != 0) {
                targetDir.deleteRecursively()
                fail("Giải nén thất bại (mã lỗi libarchive: $res).")
                return
            }

            // Flatten single nested root directory if present
            val effectiveRoot = unwrapSingleChildDir(targetDir)
            NomediaHelper.ensureNomedia(gamesRoot, targetDir, effectiveRoot)
            val detection = EngineDetector.detect(effectiveRoot)
            val cleanTitle = archiveName
                .substringBeforeLast('.')
                .replace('_', ' ')
                .trim()
                .ifEmpty { effectiveRoot.name }

            val sourceType = when (archiveName.lowercase(Locale.ROOT).substringAfterLast('.')) {
                "7z" -> "ARCHIVE_7Z"
                "rar" -> "ARCHIVE_RAR"
                else -> "ARCHIVE_ZIP"
            }

            val repo = (application as GameLauncherApp).repository
            repo.saveGameFromDetection(
                title = cleanTitle,
                sourceType = sourceType,
                detection = detection,
                gameId = gameId
            )

            _progress.value = ImportProgress(
                active = false,
                title = cleanTitle,
                stage = "Hoàn tất!",
                completedGameTitle = cleanTitle,
                targetDirPath = effectiveRoot.absolutePath
            )
            updateNotification("Đã thêm game: $cleanTitle")
        } catch (t: Throwable) {
            targetDir.deleteRecursively()
            fail(t.message ?: "Lỗi không xác định khi nhập game.")
        } finally {
            tempArchive?.delete()
            stopForeground(STOP_FOREGROUND_DETACH)
            stopSelf()
        }
    }

    private fun fail(message: String) {
        _progress.value = ImportProgress(active = false, error = message)
    }

    private fun unwrapSingleChildDir(dir: File): File {
        var cur = dir
        repeat(2) {
            val children = cur.listFiles() ?: return cur
            if (children.size == 1 && children[0].isDirectory) {
                cur = children[0]
            } else {
                return cur
            }
        }
        return cur
    }

    private fun resolveDirectPath(uri: Uri): String? {
        if ("file".equals(uri.scheme, ignoreCase = true)) return uri.path
        val doc = DocumentFile.fromSingleUri(this, uri)
        val docId = doc?.uri?.lastPathSegment ?: return null
        if (docId.startsWith("primary:")) {
            val rel = docId.removePrefix("primary:")
            return File(Environment.getExternalStorageDirectory(), rel).absolutePath
        }
        return null
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Nhập & Giải nén game",
                NotificationManager.IMPORTANCE_LOW
            )
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("H18 Player")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(text: String) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIF_ID, buildNotification(text))
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
