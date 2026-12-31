package com.personal.gamelauncher.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SaveBackupInfo(
    val file: File,
    val name: String,
    val sizeBytes: Long,
    val lastModified: Long
)

object SaveBackupManager {
    private const val PCRUNTIME_SAVES_AUTHORITY = "com.personal.pcruntime.saves"

    fun listBackups(game: GameEntity): List<SaveBackupInfo> {
        val dir = File(game.saveBackupDir)
        if (!dir.isDirectory) return emptyList()
        return (dir.listFiles() ?: emptyArray())
            .filter { it.isFile && it.name.endsWith(".zip", ignoreCase = true) }
            .sortedByDescending { it.lastModified() }
            .map { SaveBackupInfo(it, it.name, it.length(), it.lastModified()) }
    }

    suspend fun backupUnitySave(context: Context, game: GameEntity): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val builder = Uri.Builder()
                .scheme("content")
                .authority(PCRUNTIME_SAVES_AUTHORITY)
                .appendPath("export")
                .appendPath(game.id)
            if (!game.unityCompany.isNullOrBlank()) {
                builder.appendQueryParameter("company", game.unityCompany)
            }
            if (!game.unityProduct.isNullOrBlank()) {
                builder.appendQueryParameter("product", game.unityProduct)
            }
            if (game.customSavePaths.isNotBlank()) {
                builder.appendQueryParameter("extraPaths", game.customSavePaths)
            }
            val uri = builder.build()

            val dir = File(game.saveBackupDir)
            if (!dir.isDirectory) dir.mkdirs()
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val outFile = File(dir, "save_${stamp}.zip")

            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(outFile).use { output ->
                    input.copyTo(output, bufferSize = 16384)
                }
            } ?: error("Không mở được dữ liệu save từ PC Runtime. Hãy đảm bảo PC Runtime đã cài và cùng chữ ký.")

            outFile
        }
    }

    suspend fun restoreUnitySave(context: Context, game: GameEntity, backupZip: File): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(backupZip.isFile) { "Không tìm thấy file sao lưu." }
                val uri = Uri.Builder()
                    .scheme("content")
                    .authority(PCRUNTIME_SAVES_AUTHORITY)
                    .appendPath("import")
                    .appendPath(game.id)
                    .build()

                context.contentResolver.openOutputStream(uri, "w")?.use { output ->
                    FileInputStream(backupZip).use { input ->
                        input.copyTo(output, bufferSize = 16384)
                    }
                    output.flush()
                } ?: error("Không thể ghi dữ liệu save sang PC Runtime.")
            }
        }
}
