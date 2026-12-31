package com.personal.gamelauncher

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.lifecycleScope
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.personal.gamelauncher.bridge.LocalLogUploader
import com.personal.gamelauncher.bridge.PcRuntimeLauncher
import com.personal.gamelauncher.bridge.PcRuntimeStatus
import com.personal.gamelauncher.data.GameConfigEntity
import com.personal.gamelauncher.data.GameEntity
import com.personal.gamelauncher.data.SaveBackupInfo
import com.personal.gamelauncher.data.SaveBackupManager
import com.personal.gamelauncher.importer.EngineDetector
import com.personal.gamelauncher.importer.ImportForegroundService
import com.personal.gamelauncher.security.IntegrityReport
import com.personal.gamelauncher.security.NativeSecurityGuard
import com.personal.gamelauncher.ui.AppLockScreen
import com.personal.gamelauncher.ui.CrashRecoveryDialog
import com.personal.gamelauncher.ui.CrashReportUi
import com.personal.gamelauncher.ui.GameConfigScreen
import com.personal.gamelauncher.ui.GameLauncherTheme
import com.personal.gamelauncher.ui.LibraryScreen
import com.personal.gamelauncher.ui.LogViewerScreen
import com.personal.gamelauncher.ui.TamperBlockedScreen
import com.personal.gamelauncher.ui.UpdateScreen
import com.personal.gamelauncher.updater.GitHubUpdater
import com.personal.gamelauncher.updater.UpdateManifestParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : ComponentActivity() {
    private val app by lazy { application as GameLauncherApp }
    private val repo by lazy { app.repository }

    private var pendingCrashReport = mutableStateOf<CrashReportUi?>(null)
    private var pcRuntimeStatusState = mutableStateOf(PcRuntimeStatus(installed = false))
    private var hasAllFilesAccessState = mutableStateOf(false)
    private var navToLogsTrigger = mutableStateOf<String?>(null)
    private var integrityState = mutableStateOf(IntegrityReport(ok = true, flags = 0, details = emptyList()))
    private var appLockEnabledState = mutableStateOf(false)
    private var unlockedState = mutableStateOf(false)
    private var autoCheckStarted = false
    private var launchedSessionId: String? = null
    private var launchedGameId: String? = null

    private val lockPrefs by lazy { getSharedPreferences("applock_state", MODE_PRIVATE) }

    private val requestNotifPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    private val pickFolderLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) importFromFolderUri(uri)
    }

    private val pickArchiveLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val doc = DocumentFile.fromSingleUri(this, uri)
            val name = doc?.name ?: "game.zip"
            val ext = name.substringAfterLast('.', "").lowercase()
            if (ext !in setOf("zip", "7z", "rar")) {
                Toast.makeText(this, "Chỉ hỗ trợ file .zip, .7z hoặc .rar", Toast.LENGTH_LONG).show()
                return@registerForActivityResult
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                requestNotifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            ImportForegroundService.startArchiveImport(this, uri, name)
        }
    }

    private val launchPcRuntimeLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { activityResult ->
        val sid = launchedSessionId
        val gid = launchedGameId
        launchedSessionId = null
        launchedGameId = null
        PcRuntimeLauncher.clearActiveSession(this)

        if (sid != null && gid != null) {
            val data = activityResult.data
            val exitCode = data?.getIntExtra("exit_code", -1) ?: -1
            val crashed = data?.getBooleanExtra("crashed", exitCode != 0) ?: true
            val durationMs = data?.getLongExtra("duration_ms", 0L) ?: 0L
            val summary = data?.getStringExtra("error_summary")
                ?: if (crashed) "Phiên chạy PC Runtime bị đóng bất thường." else null

            lifecycleScope.launch {
                repo.finishSessionLog(sid, exitCode, crashed, durationMs, summary)
                if (crashed) {
                    val game = repo.getGame(gid)
                    val cfg = repo.getConfig(gid)
                    if (game != null && cfg != null) {
                        pendingCrashReport.value = CrashReportUi(sid, gid, game.title, exitCode, summary, cfg)
                        if (LocalLogUploader.isAutoUploadOnCrash(this@MainActivity)) {
                            uploadCrashSessionToPc(sid, gid, showToast = true)
                        }
                    }
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        refreshSystemStates()

        val integrity = NativeSecurityGuard.checkIntegrity(this)
        integrityState.value = integrity
        val lockEnabled = NativeSecurityGuard.isAppLockEnabled()
        appLockEnabledState.value = lockEnabled
        unlockedState.value = !lockEnabled
        applySecureFlag(locked = !integrity.ok || (lockEnabled && !unlockedState.value))

        if (integrity.ok && unlockedState.value) {
            maybeRunAutoUpdateCheck()
        }

        setContent {
            GameLauncherTheme {
                val curIntegrity by integrityState
                val lockEnabledUi by appLockEnabledState
                val unlocked by unlockedState

                if (!curIntegrity.ok) {
                    TamperBlockedScreen(
                        report = curIntegrity,
                        onExit = { finishAffinity() }
                    )
                    return@GameLauncherTheme
                }

                if (lockEnabledUi && !unlocked) {
                    AppLockScreen(
                        initialFailedAttempts = lockPrefs.getInt("failed_attempts", 0),
                        initialLockoutUntilMs = lockPrefs.getLong("lockout_until_ms", 0L),
                        onVerify = { chars ->
                            withContext(Dispatchers.Default) {
                                NativeSecurityGuard.verifyPassphrase(chars)
                            }
                        },
                        onFailedAttempt = { attempts, untilMs ->
                            lockPrefs.edit()
                                .putInt("failed_attempts", attempts)
                                .putLong("lockout_until_ms", untilMs)
                                .apply()
                        },
                        onUnlocked = {
                            lockPrefs.edit()
                                .remove("failed_attempts")
                                .remove("lockout_until_ms")
                                .apply()
                            unlockedState.value = true
                            applySecureFlag(locked = false)
                            maybeRunAutoUpdateCheck()
                        },
                        onExit = { finishAffinity() }
                    )
                    return@GameLauncherTheme
                }

                val navController = rememberNavController()
                val scope = rememberCoroutineScope()

                val games by repo.gamesFlow.collectAsState(initial = emptyList())
                val configsList by repo.configsFlow.collectAsState(initial = emptyList())
                val configsMap = remember(configsList) { configsList.associateBy { it.gameId } }
                val logs by repo.recentLogsFlow.collectAsState(initial = emptyList())
                val gamesMap = remember(games) { games.associateBy { it.id } }
                val importProgress by ImportForegroundService.progress.collectAsState()

                val runtimeStatus by pcRuntimeStatusState
                val allFilesAccess by hasAllFilesAccessState
                val crashReport by pendingCrashReport
                val pendingLogsRoute by navToLogsTrigger

                LaunchedEffect(pendingLogsRoute) {
                    if (pendingLogsRoute != null) {
                        navToLogsTrigger.value = null
                        navController.navigate("logs")
                    }
                }

                NavHost(navController = navController, startDestination = "library") {
                    composable("library") {
                        LibraryScreen(
                            games = games,
                            configs = configsMap,
                            pcRuntimeStatus = runtimeStatus,
                            hasAllFilesAccess = allFilesAccess,
                            importProgress = importProgress,
                            onRequestStorageAccess = { requestAllFilesAccess() },
                            onAddFromFolder = { pickFolderLauncher.launch(null) },
                            onAddFromArchive = { pickArchiveLauncher.launch(arrayOf("*/*")) },
                            onCancelImport = { ImportForegroundService.requestCancel() },
                            onDismissImportResult = { ImportForegroundService.clearResult() },
                            onPlayGame = { game -> launchGame(game) },
                            onOpenConfig = { game -> navController.navigate("config/${game.id}") },
                            onOpenLogs = { navController.navigate("logs") },
                            onOpenUpdater = { navController.navigate("updater") },
                            showLockAction = lockEnabledUi,
                            onLockNow = {
                                unlockedState.value = false
                                applySecureFlag(locked = true)
                            },
                            onDeleteGame = { game, deleteFiles ->
                                scope.launch { repo.deleteGame(game, deleteFiles) }
                            }
                        )
                    }

                    composable("config/{gameId}") { backStackEntry ->
                        val gameId = backStackEntry.arguments?.getString("gameId") ?: return@composable
                        val game = gamesMap[gameId]
                        val cfg = configsMap[gameId]
                        var backups by remember(gameId) { mutableStateOf<List<SaveBackupInfo>>(emptyList()) }
                        var statusMsg by remember(gameId) { mutableStateOf<String?>(null) }

                        LaunchedEffect(game?.saveBackupDir) {
                            if (game != null) backups = SaveBackupManager.listBackups(game)
                        }

                        if (game != null && cfg != null) {
                            GameConfigScreen(
                                game = game,
                                initialConfig = cfg,
                                backups = backups,
                                statusMessage = statusMsg,
                                onBack = { navController.popBackStack() },
                                onSave = { updatedGame, updatedCfg ->
                                    scope.launch {
                                        repo.updateGame(updatedGame)
                                        repo.saveConfig(updatedCfg)
                                        statusMsg = "Đã lưu cấu hình."
                                    }
                                },
                                onBackupSave = { target ->
                                    scope.launch {
                                        val res = SaveBackupManager.backupUnitySave(this@MainActivity, target)
                                        res.onSuccess {
                                            backups = SaveBackupManager.listBackups(target)
                                            statusMsg = "Đã sao lưu save: ${it.name}"
                                        }.onFailure {
                                            statusMsg = "Sao lưu lỗi: ${it.message}"
                                        }
                                    }
                                },
                                onRestoreSave = { target, info ->
                                    scope.launch {
                                        val res = SaveBackupManager.restoreUnitySave(this@MainActivity, target, info.file)
                                        res.onSuccess {
                                            statusMsg = "Đã khôi phục save từ ${info.name}"
                                        }.onFailure {
                                            statusMsg = "Khôi phục lỗi: ${it.message}"
                                        }
                                    }
                                }
                            )
                        }
                    }

                    composable("logs") {
                        LogViewerScreen(
                            logs = logs,
                            gamesMap = gamesMap,
                            configsMap = configsMap,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable("updater") {
                        UpdateScreen(
                            pcRuntimeStatus = runtimeStatus,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }

                crashReport?.let { report ->
                    CrashRecoveryDialog(
                        report = report,
                        onApplyFix = { fixedCfg ->
                            pendingCrashReport.value = null
                            scope.launch {
                                repo.saveConfig(fixedCfg)
                                Toast.makeText(this@MainActivity, "Đã áp dụng cấu hình khắc phục.", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onOpenLogs = {
                            pendingCrashReport.value = null
                            navToLogsTrigger.value = "open"
                        },
                        onSendLogToPc = {
                            uploadCrashSessionToPc(report.sessionId, report.gameId, showToast = true)
                        },
                        onDismiss = { pendingCrashReport.value = null }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshSystemStates()

        val integrity = NativeSecurityGuard.checkIntegrity(this)
        integrityState.value = integrity
        applySecureFlag(locked = !integrity.ok || (appLockEnabledState.value && !unlockedState.value))

        // Detect sessions where PCRuntime was killed by Android/HyperOS without returning a result.
        if (launchedSessionId == null) {
            val orphan = PcRuntimeLauncher.consumeActiveSession(this)
            if (orphan != null) {
                val (sid, gid, startMs) = orphan
                lifecycleScope.launch {
                    val duration = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
                    repo.finishSessionLog(
                        sid,
                        exitCode = -1,
                        crashed = true,
                        durationMs = duration,
                        errorSummary = "PCRuntime bị hệ thống đóng đột ngột (không trả kết quả)."
                    )
                    val game = repo.getGame(gid)
                    val cfg = repo.getConfig(gid)
                    if (game != null && cfg != null) {
                        pendingCrashReport.value = CrashReportUi(
                            sid,
                            gid,
                            game.title,
                            -1,
                            "PCRuntime bị hệ thống đóng đột ngột.",
                            cfg
                        )
                        if (LocalLogUploader.isAutoUploadOnCrash(this@MainActivity)) {
                            uploadCrashSessionToPc(sid, gid, showToast = true)
                        }
                    }
                }
            }
        }
    }

    private fun uploadCrashSessionToPc(sessionId: String, gameId: String, showToast: Boolean) {
        lifecycleScope.launch {
            val session = repo.getLog(sessionId)
            val game = repo.getGame(gameId)
            val cfg = repo.getConfig(gameId)
            val bundle = LocalLogUploader.buildDiagnosticBundle(this@MainActivity, session, game, cfg, null)
            val res = LocalLogUploader.uploadLog(LocalLogUploader.getServerUrl(this@MainActivity), bundle)
            if (showToast) {
                Toast.makeText(
                    this@MainActivity,
                    res.getOrElse { "Gửi log lỗi: ${it.message}" },
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun applySecureFlag(locked: Boolean) {
        if (locked) {
            window.setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE
            )
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    private fun maybeRunAutoUpdateCheck() {
        if (autoCheckStarted || !GitHubUpdater.isAutoCheckEnabled(this)) return
        autoCheckStarted = true
        lifecycleScope.launch {
            val repoName = GitHubUpdater.getRepo(this@MainActivity)
            GitHubUpdater.fetchManifest(repoName).onSuccess { manifest ->
                val plan = UpdateManifestParser.computeUpdatePlan(
                    manifest,
                    pcRuntimeStatusState.value.versionCode,
                    BuildConfig.VERSION_CODE.toLong()
                )
                if (plan.hasUpdates) {
                    Toast.makeText(
                        this@MainActivity,
                        "Có bản cập nhật mới trên GitHub ($repoName).",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    private fun refreshSystemStates() {
        pcRuntimeStatusState.value = PcRuntimeLauncher.checkInstalled(this)
        hasAllFilesAccessState.value = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            true
        }
    }

    private fun requestAllFilesAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val intent = Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:$packageName")
            )
            runCatching { startActivity(intent) }.onFailure {
                startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            }
        }
    }

    private fun importFromFolderUri(treeUri: Uri) {
        val docId = DocumentsContract.getTreeDocumentId(treeUri)
        if (!docId.startsWith("primary:")) {
            Toast.makeText(this, "Vui lòng chọn thư mục trong bộ nhớ trong.", Toast.LENGTH_LONG).show()
            return
        }
        val relPath = docId.removePrefix("primary:")
        val dir = File(Environment.getExternalStorageDirectory(), relPath)
        if (!dir.isDirectory) {
            Toast.makeText(this, "Không đọc được thư mục: ${dir.absolutePath}", Toast.LENGTH_LONG).show()
            return
        }

        lifecycleScope.launch {
            val detection = withContext(Dispatchers.IO) { EngineDetector.detect(dir) }
            val entity = repo.saveGameFromDetection(
                title = dir.name,
                sourceType = "FOLDER",
                detection = detection
            )
            Toast.makeText(
                this@MainActivity,
                "Đã thêm ${entity.title} (${detection.engine.label})",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun launchGame(game: GameEntity) {
        if (game.engine == "RENPY_7" || game.engine == "RENPY_8") {
            if (game.executablePath == null) {
                Toast.makeText(this, "Runtime Ren'Py native sẽ được thêm ở Giai đoạn 5.", Toast.LENGTH_LONG).show()
                return
            }
        }

        val status = PcRuntimeLauncher.checkInstalled(this)
        pcRuntimeStatusState.value = status
        if (!status.installed) {
            Toast.makeText(this, "Hãy cài đặt PC Runtime (cùng chữ ký) trước khi chạy game.", Toast.LENGTH_LONG).show()
            return
        }

        lifecycleScope.launch {
            val cfg = repo.getConfig(game.id) ?: GameConfigEntity(gameId = game.id)
            val session = repo.createSessionLog(game.id, "PC_RUNTIME")
            launchedSessionId = session.sessionId
            launchedGameId = game.id
            PcRuntimeLauncher.markActiveSession(this@MainActivity, session.sessionId, game.id)

            val intent = runCatching {
                PcRuntimeLauncher.buildAndroidIntent(game, cfg, session.sessionId)
            }.getOrElse {
                launchedSessionId = null
                launchedGameId = null
                PcRuntimeLauncher.clearActiveSession(this@MainActivity)
                Toast.makeText(this@MainActivity, it.message ?: "Không tạo được lệnh khởi chạy.", Toast.LENGTH_LONG).show()
                return@launch
            }

            runCatching { launchPcRuntimeLauncher.launch(intent) }.onFailure { err ->
                launchedSessionId = null
                launchedGameId = null
                PcRuntimeLauncher.clearActiveSession(this@MainActivity)
                repo.finishSessionLog(session.sessionId, -1, true, 0L, err.message)
                Toast.makeText(this@MainActivity, "Không gọi được PC Runtime: ${err.message}", Toast.LENGTH_LONG).show()
            }
        }
    }
}
