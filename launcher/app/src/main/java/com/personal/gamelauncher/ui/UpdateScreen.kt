package com.personal.gamelauncher.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.personal.gamelauncher.BuildConfig
import com.personal.gamelauncher.bridge.PcRuntimeStatus
import com.personal.gamelauncher.updater.ApkReleaseInfo
import com.personal.gamelauncher.updater.GitHubUpdater
import com.personal.gamelauncher.updater.InstallResultReceiver
import com.personal.gamelauncher.updater.UpdateManifestParser
import com.personal.gamelauncher.updater.UpdatePlan
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateScreen(
    pcRuntimeStatus: PcRuntimeStatus,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var repo by remember { mutableStateOf(GitHubUpdater.getRepo(context)) }
    var autoCheck by remember { mutableStateOf(GitHubUpdater.isAutoCheckEnabled(context)) }
    var checking by remember { mutableStateOf(false) }
    var downloading by remember { mutableStateOf(false) }
    var downloadFraction by remember { mutableFloatStateOf(0f) }
    var message by remember { mutableStateOf<String?>(null) }
    var plan by remember { mutableStateOf<UpdatePlan?>(null) }

    val installStatus by InstallResultReceiver.statusMessage.collectAsState()
    val canInstallUnknown = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        context.packageManager.canRequestPackageInstalls()
    } else true

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại")
                    }
                },
                title = { Text("Cập nhật (GitHub H18)", fontWeight = FontWeight.Bold) }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Phiên bản đang cài", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                    Text("Game Launcher: v${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})")
                    Text(
                        if (pcRuntimeStatus.installed) {
                            "PC Runtime: v${pcRuntimeStatus.versionName ?: "?"} (code ${pcRuntimeStatus.versionCode})"
                        } else {
                            "PC Runtime: Chưa cài đặt"
                        }
                    )
                }
            }

            OutlinedTextField(
                value = repo,
                onValueChange = {
                    repo = it
                    GitHubUpdater.setRepo(context, it)
                },
                label = { Text("GitHub Repo công khai (owner/repo)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text("Tự kiểm tra khi mở app", fontWeight = FontWeight.Medium)
                    Text(
                        "Mặc định tắt. Không tự tải hay tự cài ngầm.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = autoCheck,
                    onCheckedChange = {
                        autoCheck = it
                        GitHubUpdater.setAutoCheckEnabled(context, it)
                    }
                )
            }

            if (!canInstallUnknown && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                OutlinedButton(
                    onClick = {
                        val intent = Intent(
                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:${context.packageName}")
                        )
                        context.startActivity(intent)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Cho phép 'Cài ứng dụng không xác định'")
                }
            }

            Button(
                onClick = {
                    checking = true
                    message = null
                    InstallResultReceiver.clearMessage()
                    scope.launch {
                        val res = GitHubUpdater.fetchManifest(repo)
                        checking = false
                        res.onSuccess { manifest ->
                            val newPlan = UpdateManifestParser.computeUpdatePlan(
                                manifest,
                                installedPcRuntimeCode = pcRuntimeStatus.versionCode,
                                installedLauncherCode = BuildConfig.VERSION_CODE.toLong()
                            )
                            plan = newPlan
                            message = if (newPlan.hasUpdates) {
                                "Đã tìm thấy bản cập nhật mới. Hãy cập nhật PC Runtime trước, Game Launcher sau."
                            } else {
                                "Cả 2 APK đều đang ở phiên bản mới nhất."
                            }
                        }.onFailure { err ->
                            message = "Không kiểm tra được cập nhật: ${err.message}"
                        }
                    }
                },
                enabled = !checking && !downloading,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(if (checking) "Đang kiểm tra..." else "Kiểm tra cập nhật")
            }

            if (downloading) {
                LinearProgressIndicator(
                    progress = { downloadFraction },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            val displayMsg = installStatus ?: message
            if (!displayMsg.isNullOrBlank()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Text(
                        displayMsg,
                        modifier = Modifier.padding(12.dp),
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            plan?.orderedSteps()?.forEachIndexed { idx, (key, info) ->
                UpdateItemCard(
                    orderIndex = idx + 1,
                    title = if (key == "pcruntime") "PC Runtime" else "Game Launcher",
                    info = info,
                    enabled = !downloading,
                    onInstall = {
                        downloading = true
                        downloadFraction = 0f
                        message = "Đang tải ${if (key == "pcruntime") "PC Runtime" else "Game Launcher"} v${info.versionName}..."
                        scope.launch {
                            val dl = GitHubUpdater.downloadAndVerify(context, info, key) { got, total ->
                                downloadFraction = if (total > 0) got.toFloat() / total.toFloat() else 0f
                            }
                            downloading = false
                            dl.onSuccess { apk ->
                                message = "Xác thực SHA-256 thành công. Đang mở trình cài đặt..."
                                GitHubUpdater.installApkWithPackageInstaller(context, apk).onFailure {
                                    message = "Mở trình cài đặt lỗi: ${it.message}"
                                }
                            }.onFailure {
                                message = it.message
                            }
                        }
                    }
                )
            }

            Spacer(Modifier.height(16.dp))
            Text(
                "Lưu ý: Không nhúng token GitHub vào APK. Ứng dụng luôn kiểm tra size & SHA-256 trước khi mở trình cài đặt.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun UpdateItemCard(
    orderIndex: Int,
    title: String,
    info: ApkReleaseInfo,
    enabled: Boolean,
    onInstall: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                "Bước $orderIndex: $title v${info.versionName} (code ${info.versionCode})",
                fontWeight = FontWeight.Bold
            )
            Text(
                "Kích thước: ${info.size / (1024 * 1024)} MB · SHA-256: ${info.sha256.take(16)}...",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (info.notes.isNotBlank()) {
                Text(info.notes, style = MaterialTheme.typography.bodySmall)
            }
            Button(
                onClick = onInstall,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.SystemUpdate, null)
                Spacer(Modifier.width(8.dp))
                Text("Tải & cài $title")
            }
        }
    }
}
