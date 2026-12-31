package com.personal.gamelauncher.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "games")
data class GameEntity(
    @PrimaryKey val id: String,
    val title: String,
    val engine: String, // UNITY_MONO | UNITY_IL2CPP | RENPY_7 | RENPY_8 | PC_OTHER
    val rootDir: String,
    val executablePath: String?,
    val renpyVersion: String? = null,
    val iconPath: String? = null,
    val sourceType: String = "FOLDER", // FOLDER | ARCHIVE_ZIP | ARCHIVE_7Z | ARCHIVE_RAR
    val unityCompany: String? = null,
    val unityProduct: String? = null,
    val customSavePaths: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val lastPlayedAt: Long? = null,
    val playTimeMs: Long = 0L,
    val saveBackupDir: String
)

@Entity(
    tableName = "game_configs",
    foreignKeys = [
        ForeignKey(
            entity = GameEntity::class,
            parentColumns = ["id"],
            childColumns = ["gameId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class GameConfigEntity(
    @PrimaryKey val gameId: String,
    val resolution: String = "1280x720",
    val graphicsDriver: String = "turnip", // turnip | vortek
    val dxWrapper: String = "dxvk",        // dxvk | vkd3d | wined3d
    val dxvkVersion: String = "2.4.1",     // 1.10.3 | 2.4.1
    val box64Preset: String = "UNITY_MONO",// UNITY_MONO | UNITY_IL2CPP | STABILITY | PERFORMANCE | CUSTOM
    val box64CustomEnvJson: String? = null,
    val execArgs: String = "",
    val forceFullscreen: Boolean = true,
    val forceRunViaPcRuntime: Boolean = false,
    val controlProfileId: String? = null,
    val extraEnvVarsJson: String? = null,
    val fpsLimit: Int = 0, // 0 = off, 30 / 45 / 60 / 90 / 120
    val hudMode: Int = 0   // 0 = off, 1 = simple FPS, 2 = full HUD
)

@Entity(
    tableName = "run_session_logs",
    foreignKeys = [
        ForeignKey(
            entity = GameEntity::class,
            parentColumns = ["id"],
            childColumns = ["gameId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("gameId")]
)
data class RunSessionLogEntity(
    @PrimaryKey val sessionId: String,
    val gameId: String,
    val runtime: String, // PC_RUNTIME | RENPY_7 | RENPY_8
    val startedAt: Long,
    val endedAt: Long? = null,
    val exitCode: Int? = null,
    val crashed: Boolean = false,
    val logFilePath: String,
    val errorSummary: String? = null
)

@Entity(tableName = "control_profiles")
data class ControlProfileEntity(
    @PrimaryKey val id: String,
    val name: String,
    val engineTarget: String, // PC | RENPY
    val layoutJson: String,
    val mouseMode: String = "RELATIVE", // RELATIVE | ABSOLUTE
    val updatedAt: Long = System.currentTimeMillis()
)
