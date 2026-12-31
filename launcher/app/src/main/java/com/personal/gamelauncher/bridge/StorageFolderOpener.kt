package com.personal.gamelauncher.bridge

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Environment
import android.provider.DocumentsContract
import java.io.File

/**
 * Resolves and opens the extracted game folder in Android's file manager,
 * falling back cleanly to copying the exact path to Clipboard if no handler exists.
 */
object StorageFolderOpener {
    fun defaultExtractedGamesDir(): File =
        File(Environment.getExternalStorageDirectory(), "Games")

    fun toPrimaryRelativePath(
        absPath: String,
        externalRootPath: String = Environment.getExternalStorageDirectory().absolutePath
    ): String? {
        val normRoot = externalRootPath.replace('\\', '/').trimEnd('/')
        val normPath = absPath.replace('\\', '/').trimEnd('/')
        if (normRoot.isEmpty()) return null
        if (normPath == normRoot) return ""
        val prefix = "$normRoot/"
        return if (normPath.startsWith(prefix)) normPath.removePrefix(prefix) else null
    }

    fun openFolder(context: Context, dirPath: String): Result<String> {
        return runCatching {
            val raw = File(dirPath)
            val dir = when {
                raw.isDirectory -> raw
                raw.isFile -> raw.parentFile ?: raw
                else -> raw.apply { mkdirs() }
            }
            val rel = toPrimaryRelativePath(dir.absolutePath)
            if (rel != null) {
                val docUri = DocumentsContract.buildDocumentUri(
                    "com.android.externalstorage.documents",
                    "primary:$rel"
                )
                val candidates = listOf(
                    Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(docUri, DocumentsContract.Document.MIME_TYPE_DIR)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    },
                    Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(docUri, "resource/folder")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    },
                    Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
                        putExtra(DocumentsContract.EXTRA_INITIAL_URI, docUri)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
                for (intent in candidates) {
                    try {
                        context.startActivity(intent)
                        return@runCatching "Đang mở thư mục: ${dir.absolutePath}"
                    } catch (_: ActivityNotFoundException) {
                        // Try next handler
                    } catch (_: SecurityException) {
                        // Try next handler
                    }
                }
            }

            copyPathToClipboard(context, dir.absolutePath)
            "Không tìm thấy app Quản lý tệp phù hợp. Đã sao chép đường dẫn: ${dir.absolutePath}"
        }
    }

    fun copyPathToClipboard(context: Context, path: String) {
        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cb.setPrimaryClip(ClipData.newPlainText("h18_folder_path", path))
    }
}
