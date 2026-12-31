package com.personal.gamelauncher.bridge

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.FileNotFoundException

/**
 * Signature-protected ContentProvider exposing session log and save routes to PCRuntime:
 *   content://com.personal.gamelauncher.bridge/logs/<sessionId>
 *   content://com.personal.gamelauncher.bridge/saves/<gameId>
 */
class GameBridgeProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val ctx = context ?: throw FileNotFoundException("No context")
        val segments = uri.pathSegments
        if (segments.size < 2) throw FileNotFoundException("Invalid URI: $uri")

        val category = segments[0]
        val safeId = segments[1].replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val file = when (category) {
            "logs" -> {
                val dir = File(ctx.filesDir, "logs")
                if (!dir.isDirectory) dir.mkdirs()
                File(dir, "$safeId.log")
            }
            "saves" -> {
                val dir = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "backups/$safeId")
                if (!dir.isDirectory) dir.mkdirs()
                File(dir, "latest_sync.zip")
            }
            else -> throw FileNotFoundException("Unsupported category: $category")
        }

        val pfdMode = when {
            mode.contains("w") && mode.contains("t") ->
                ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_TRUNCATE or ParcelFileDescriptor.MODE_READ_WRITE
            mode.contains("w") ->
                ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_READ_WRITE
            else -> ParcelFileDescriptor.MODE_READ_ONLY
        }
        return ParcelFileDescriptor.open(file, pfdMode)
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? = null

    override fun getType(uri: Uri): String? = when (uri.pathSegments.firstOrNull()) {
        "logs" -> "text/plain"
        "saves" -> "application/zip"
        else -> null
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = uri
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
