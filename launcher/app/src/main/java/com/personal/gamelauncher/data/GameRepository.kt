package com.personal.gamelauncher.data

import android.content.Context
import com.personal.gamelauncher.importer.DetectedEngine
import com.personal.gamelauncher.importer.DetectionResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class GameRepository(
    private val context: Context,
    private val db: AppDatabase
) {
    val gamesFlow: Flow<List<GameEntity>> = db.gameDao().observeAll()
    val configsFlow: Flow<List<GameConfigEntity>> = db.gameConfigDao().observeAll()
    val recentLogsFlow: Flow<List<RunSessionLogEntity>> = db.sessionLogDao().observeRecent()

    fun observeGame(id: String): Flow<GameEntity?> = db.gameDao().observeById(id)
    fun observeConfig(gameId: String): Flow<GameConfigEntity?> = db.gameConfigDao().observeByGameId(gameId)
    fun observeLogsForGame(gameId: String): Flow<List<RunSessionLogEntity>> = db.sessionLogDao().observeByGameId(gameId)

    suspend fun getGame(id: String): GameEntity? = db.gameDao().getById(id)
    suspend fun getConfig(gameId: String): GameConfigEntity? = db.gameConfigDao().getByGameId(gameId)
    suspend fun getLog(sessionId: String): RunSessionLogEntity? = db.sessionLogDao().getById(sessionId)

    suspend fun saveGameFromDetection(
        title: String,
        sourceType: String,
        detection: DetectionResult,
        gameId: String = UUID.randomUUID().toString()
    ): GameEntity {
        val backupDir = File(context.getExternalFilesDir(null) ?: context.filesDir, "backups/$gameId")
        backupDir.mkdirs()

        val entity = GameEntity(
            id = gameId,
            title = title.ifBlank { detection.gameRootDir.name },
            engine = detection.engine.id,
            rootDir = detection.gameRootDir.absolutePath,
            executablePath = detection.executablePath,
            renpyVersion = detection.renpyVersion,
            sourceType = sourceType,
            unityCompany = detection.unityCompany,
            unityProduct = detection.unityProduct,
            saveBackupDir = backupDir.absolutePath
        )

        val defaultPreset = when (detection.engine) {
            DetectedEngine.UNITY_IL2CPP -> "UNITY_IL2CPP"
            DetectedEngine.UNITY_MONO -> "UNITY_MONO"
            else -> "STABILITY"
        }

        val config = GameConfigEntity(
            gameId = gameId,
            resolution = "1280x720",
            graphicsDriver = "turnip",
            dxWrapper = "dxvk",
            dxvkVersion = "2.4.1",
            box64Preset = defaultPreset,
            execArgs = "",
            forceFullscreen = true
        )

        db.gameDao().upsert(entity)
        db.gameConfigDao().upsert(config)
        return entity
    }

    suspend fun updateGame(game: GameEntity) = db.gameDao().update(game)
    suspend fun saveConfig(config: GameConfigEntity) = db.gameConfigDao().upsert(config)

    suspend fun deleteGame(game: GameEntity, deleteFiles: Boolean = false) = withContext(Dispatchers.IO) {
        db.gameDao().delete(game)
        if (deleteFiles) {
            val root = File(game.rootDir)
            if (root.exists()) {
                runCatching { root.deleteRecursively() }
            }
        }
    }

    suspend fun createSessionLog(gameId: String, runtime: String): RunSessionLogEntity {
        val sessionId = UUID.randomUUID().toString()
        val logDir = File(context.filesDir, "logs")
        logDir.mkdirs()
        val logFile = File(logDir, "$sessionId.log")
        if (!logFile.exists()) logFile.createNewFile()

        val entity = RunSessionLogEntity(
            sessionId = sessionId,
            gameId = gameId,
            runtime = runtime,
            startedAt = System.currentTimeMillis(),
            logFilePath = logFile.absolutePath
        )
        db.sessionLogDao().upsert(entity)
        return entity
    }

    suspend fun finishSessionLog(
        sessionId: String,
        exitCode: Int,
        crashed: Boolean,
        durationMs: Long,
        errorSummary: String?
    ) {
        val existing = db.sessionLogDao().getById(sessionId) ?: return
        val updated = existing.copy(
            endedAt = System.currentTimeMillis(),
            exitCode = exitCode,
            crashed = crashed,
            errorSummary = errorSummary
        )
        db.sessionLogDao().upsert(updated)

        val game = db.gameDao().getById(existing.gameId)
        if (game != null) {
            db.gameDao().update(
                game.copy(
                    lastPlayedAt = System.currentTimeMillis(),
                    playTimeMs = game.playTimeMs + durationMs.coerceAtLeast(0L)
                )
            )
        }
    }

    suspend fun deleteLog(log: RunSessionLogEntity) {
        runCatching { File(log.logFilePath).delete() }
        db.sessionLogDao().deleteById(log.sessionId)
    }
}
