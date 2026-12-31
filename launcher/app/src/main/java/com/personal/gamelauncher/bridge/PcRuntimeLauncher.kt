package com.personal.gamelauncher.bridge

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.personal.gamelauncher.data.GameConfigEntity
import com.personal.gamelauncher.data.GameEntity

data class PcRuntimeStatus(
    val installed: Boolean,
    val versionName: String? = null,
    val versionCode: Long = 0L
)

/**
 * Pure Kotlin contract holder for SPEC v1.1 Section 6.2 extras so JVM tests
 * can verify every key and URI without Android runtime stubs.
 */
data class LaunchIntentPayload(
    val action: String,
    val targetPackage: String,
    val targetClass: String,
    val extras: Map<String, Any?>,
    val logUriString: String,
    val saveSyncUriString: String
)

object PcRuntimeLauncher {
    const val PC_RUNTIME_PACKAGE = "com.h18.pcrt"
    const val PC_RUNTIME_LAUNCH_ACTIVITY = "com.personal.pcruntime.GameLaunchActivity"
    const val ACTION_LAUNCH_GAME = "com.personal.pcruntime.ACTION_LAUNCH_GAME"
    const val BRIDGE_AUTHORITY = "com.personal.gamelauncher.bridge"

    private const val PREFS_NAME = "active_session_prefs"
    private const val KEY_ACTIVE_SESSION_ID = "active_session_id"
    private const val KEY_ACTIVE_GAME_ID = "active_game_id"
    private const val KEY_ACTIVE_START_MS = "active_start_ms"

    fun checkInstalled(context: Context): PcRuntimeStatus {
        return try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    PC_RUNTIME_PACKAGE,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(PC_RUNTIME_PACKAGE, 0)
            }
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
            PcRuntimeStatus(installed = true, versionName = info.versionName, versionCode = code)
        } catch (_: PackageManager.NameNotFoundException) {
            PcRuntimeStatus(installed = false)
        }
    }

    fun buildPayload(game: GameEntity, config: GameConfigEntity, sessionId: String): LaunchIntentPayload {
        val exePath = game.executablePath ?: error("Game chưa có đường dẫn file .exe")
        val logUriStr = "content://$BRIDGE_AUTHORITY/logs/$sessionId"
        val saveUriStr = "content://$BRIDGE_AUTHORITY/saves/${game.id}"

        val extras = linkedMapOf<String, Any?>(
            "game_id" to game.id,
            "game_name" to game.title,
            "exe_path" to exePath,
            "working_dir" to game.rootDir,
            "engine_subtype" to when (game.engine) {
                "RENPY_7", "RENPY_8" -> "RENPY_FALLBACK"
                else -> game.engine
            },
            "resolution" to config.resolution,
            "graphics_driver" to config.graphicsDriver,
            "dx_wrapper" to config.dxWrapper,
            "dxvk_version" to config.dxvkVersion,
            "box64_preset" to config.box64Preset,
            "box64_custom_env" to config.box64CustomEnvJson,
            "exec_args" to config.execArgs,
            "force_fullscreen" to config.forceFullscreen,
            "extra_env_vars" to config.extraEnvVarsJson,
            "control_profile_id" to config.controlProfileId,
            "fps_limit" to config.fpsLimit,
            "hud_mode" to config.hudMode
        )

        return LaunchIntentPayload(
            action = ACTION_LAUNCH_GAME,
            targetPackage = PC_RUNTIME_PACKAGE,
            targetClass = PC_RUNTIME_LAUNCH_ACTIVITY,
            extras = extras,
            logUriString = logUriStr,
            saveSyncUriString = saveUriStr
        )
    }

    fun buildAndroidIntent(game: GameEntity, config: GameConfigEntity, sessionId: String): Intent {
        val payload = buildPayload(game, config, sessionId)
        val intent = Intent(payload.action).apply {
            component = ComponentName(payload.targetPackage, payload.targetClass)
            for ((k, v) in payload.extras) {
                when (v) {
                    is String -> putExtra(k, v)
                    is Boolean -> putExtra(k, v)
                    is Int -> putExtra(k, v)
                    is Long -> putExtra(k, v)
                }
            }
            putExtra("log_uri", Uri.parse(payload.logUriString))
            putExtra("save_sync_uri", Uri.parse(payload.saveSyncUriString))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
        return intent
    }

    fun markActiveSession(context: Context, sessionId: String, gameId: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_ACTIVE_SESSION_ID, sessionId)
            .putString(KEY_ACTIVE_GAME_ID, gameId)
            .putLong(KEY_ACTIVE_START_MS, System.currentTimeMillis())
            .apply()
    }

    fun consumeActiveSession(context: Context): Triple<String, String, Long>? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val sid = prefs.getString(KEY_ACTIVE_SESSION_ID, null) ?: return null
        val gid = prefs.getString(KEY_ACTIVE_GAME_ID, null) ?: return null
        val start = prefs.getLong(KEY_ACTIVE_START_MS, System.currentTimeMillis())
        clearActiveSession(context)
        return Triple(sid, gid, start)
    }

    fun clearActiveSession(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply()
    }
}
