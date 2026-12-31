package com.personal.gamelauncher.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.personal.gamelauncher.BuildConfig
import com.personal.gamelauncher.bridge.PcRuntimeStatus
import com.personal.gamelauncher.updater.ApkReleaseInfo
import com.personal.gamelauncher.updater.GitHubUpdater
import com.personal.gamelauncher.updater.InstallResultReceiver
import com.personal.gamelauncher.updater.UpdateManifestParser
import com.personal.gamelauncher.updater.UpdatePlan
import kotlinx.coroutines.launch
import java.io.File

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
    var progressText by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var messageIsError by remember { mutableStateOf(false) }
    var plan by remember { mutableStateOf<UpdatePlan?>(null) }
    var lastVerifiedApk by remember { mutableStateOf<File?>(null) }

    val installStatus by InstallResultReceiver.statusMessage.collectAsState()
    var canInstallUnknown by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.packageManager.canRequestPackageInstalls()
            } else true
        )
    }

    // Refresh unknown-sources permission when user returns from Android Settings.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                canInstallUnknown = context.packageManager.canRequestPackageInstalls()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Launch PackageInstaller confirmation from foreground Activity (avoids Android 14-17 BAL block).
    LaunchedEffect(Unit) {
        InstallResultReceiver.pendingConfirmIntent.collect { confirmIntent ->
            runCatching { context.startActivity(confirmIntent) }
                .onFailure {
                    messageIsError = true
                    message = "Không mở được xác nhận cài đặt: ${it.message}"
                }
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = H18Colors.Primary,
        unfocusedBorderColor = H18Colors.Border,
        focusedLabelColor = H18Colors.AccentLight,
        unfocusedLabelColor = H18Colors.TextSecondary,
        cursorColor = H18Colors.Primary,
        focusedTextColor = H18Colors.TextPrimary,
        unfocusedTextColor = H18Colors.TextPrimary,
        focusedContainerColor = H18Colors.Background,
        unfocusedContainerColor = H18Colors.Background
    )

    Scaffold(
        containerColor = H18Colors.Background,
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = H18Colors.SurfaceGlass,
                        titleContentColor = H18Colors.TextPrimary,
                        navigationIconContentColor = H18Colors.TextPrimary
                    ),
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Quay lại")
                        }
                    },
                    title = { Text("Cập nhật", style = MaterialTheme.typography.titleLarge) }
                )
                HorizontalDivider(thickness = 1.dp, color = H18Colors.Border)
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(H18Spacing.md),
            verticalArrangement = Arrangement.spacedBy(H18Spacing.sm)
        ) {
            H18SectionHeader("Phiên bản hiện tại")
            H18Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("H18 Player", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "v${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})",
                        style = MaterialTheme.typography.labelSmall,
                        color = H18Colors.AccentLight
                    )
                }
                Spacer(Modifier.height(H18Spacing.xs))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("H18 PC Runtime", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = if (pcRuntimeStatus.installed) {
                            "v${pcRuntimeStatus.versionName ?: "?"} (code ${pcRuntimeStatus.versionCode})"
                        } else {
                            "Chưa cài đặt"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (pcRuntimeStatus.installed) H18Colors.AccentLight else H18Colors.Error
                    )
                }
            }

            H18Card(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = repo,
                    onValueChange = {
                        repo = it
                        GitHubUpdater.setRepo(context, it)
                    },
                    label = { Text("GitHub Repo công khai (owner/repo)") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(H18Spacing.xs))
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text("Tự kiểm tra khi mở app", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Mặc định tắt. Không tự tải hay tự cài ngầm.",
                            style = MaterialTheme.typography.bodySmall,
                            color = H18Colors.TextSecondary
                        )
                    }
                    Switch(
                        checked = autoCheck,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = H18Colors.OnPrimary,
                            checkedTrackColor = H18Colors.Primary,
                            uncheckedThumbColor = H18Colors.TextSecondary,
                            uncheckedTrackColor = H18Colors.Background,
                            uncheckedBorderColor = H18Colors.Border
                        ),
                        onCheckedChange = {
                            autoCheck = it
                            GitHubUpdater.setAutoCheckEnabled(context, it)
                        }
                    )
                }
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
                    border = BorderStroke(1.dp, H18Colors.Primary),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Cho phép 'Cài ứng dụng không xác định'", color = H18Colors.AccentLight)
                }
            }

            Button(
                onClick = {
                    checking = true
                    message = null
                    messageIsError = false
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
                            messageIsError = false
                            message = if (newPlan.hasUpdates) {
                                "Đã tìm thấy bản cập nhật mới. Hãy cập nhật H18 PC Runtime trước, H18 Player sau."
                            } else {
                                "Cả 2 APK đều đang ở phiên bản mới nhất."
                            }
                        }.onFailure { err ->
                            messageIsError = true
                            message = "Không kiểm tra được cập nhật: ${err.message}"
                        }
                    }
                },
                enabled = !checking && !downloading,
                colors = ButtonDefaults.buttonColors(
                    containerColor = H18Colors.Primary,
                    contentColor = H18Colors.OnPrimary,
                    disabledContainerColor = H18Colors.Border,
                    disabledContentColor = H18Colors.TextSecondary
                ),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(H18Spacing.xs))
                Text(if (checking) "Đang kiểm tra..." else "Kiểm tra cập nhật")
            }

            if (downloading) {
                H18Card(modifier = Modifier.fillMaxWidth(), borderColor = H18Colors.Primary) {
                    Text("Đang tải bản cập nhật...", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(H18Spacing.xs))
                    LinearProgressIndicator(
                        progress = { downloadFraction },
                        color = H18Colors.Primary,
                        trackColor = H18Colors.Border,
                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp))
                    )
                    if (!progressText.isNullOrBlank()) {
                        Spacer(Modifier.height(H18Spacing.xs))
                        Text(
                            progressText.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = H18Colors.TextSecondary
                        )
                    }
                }
            }

            val displayMsg = installStatus ?: message
            val isErrCard = messageIsError || (installStatus?.contains("lỗi", ignoreCase = true) == true) ||
                (installStatus?.contains("thất bại", ignoreCase = true) == true)
            if (!displayMsg.isNullOrBlank()) {
                H18Card(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = if (isErrCard) H18Colors.Error else H18Colors.Primary
                ) {
                    Text(
                        text = displayMsg,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isErrCard) H18Colors.Error else H18Colors.TextPrimary
                    )
                }
            }

            lastVerifiedApk?.takeIf { it.isFile }?.let { apkFile ->
                OutlinedButton(
                    onClick = {
                        GitHubUpdater.openWithSystemInstaller(context, apkFile).onFailure {
                            messageIsError = true
                            message = "Không mở được trình cài đặt: ${it.message}"
                        }
                    },
                    border = BorderStroke(1.dp, H18Colors.Border),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Mở lại trình cài đặt (FileProvider)", color = H18Colors.AccentLight)
                }
            }

            plan?.orderedSteps()?.forEachIndexed { idx, (key, info) ->
                val label = if (key == "pcruntime") "H18 PC Runtime" else "H18 Player"
                UpdateItemCard(
                    orderIndex = idx + 1,
                    title = label,
                    info = info,
                    enabled = !downloading,
                    onInstall = {
                        downloading = true
                        downloadFraction = 0f
                        lastVerifiedApk = null
                        progressText = "0%"
                        messageIsError = false
                        message = "Đang tải $label v${info.versionName}..."
                        scope.launch {
                            val dl = GitHubUpdater.downloadAndVerify(context, info, key) { got, total ->
                                downloadFraction = if (total > 0) got.toFloat() / total.toFloat() else 0f
                                val pct = (downloadFraction * 100f).toInt().coerceIn(0, 100)
                                progressText = "$pct% (${got / (1024 * 1024)} / ${total / (1024 * 1024)} MB)"
                            }
                            downloading = false
                            progressText = null
                            dl.onSuccess { apk ->
                                lastVerifiedApk = apk
                                messageIsError = false
                                message = "Xác thực SHA-256 thành công. Đang chuẩn bị cài đặt..."
                                GitHubUpdater.installApkWithPackageInstaller(context, apk).onFailure {
                                    messageIsError = true
                                    message = "PackageInstaller lỗi: ${it.message}. Thử bấm 'Mở lại trình cài đặt (FileProvider)'."
                                }
                            }.onFailure {
                                messageIsError = true
                                message = it.message
                            }
                        }
                    }
                )
            }

            Spacer(Modifier.height(H18Spacing.xs))
            Text(
                "Không nhúng token GitHub vào APK. Ứng dụng luôn kiểm tra kích thước & SHA-256 trước khi mở trình cài đặt.",
                style = MaterialTheme.typography.bodySmall,
                color = H18Colors.TextSecondary
            )
            Spacer(Modifier.height(H18Spacing.lg))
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
    H18Card(modifier = Modifier.fillMaxWidth()) {
        Text(
            "Bước $orderIndex: $title v${info.versionName} (code ${info.versionCode})",
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(Modifier.height(H18Spacing.xxs))
        Text(
            "${info.size / (1024 * 1024)} MB · SHA-256: ${info.sha256.take(16)}...",
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            color = H18Colors.TextSecondary
        )
        if (info.notes.isNotBlank()) {
            Spacer(Modifier.height(H18Spacing.xs))
            Text(info.notes, style = MaterialTheme.typography.bodySmall, color = H18Colors.TextPrimary)
        }
        Spacer(Modifier.height(H18Spacing.sm))
        Button(
            onClick = onInstall,
            enabled = enabled,
            colors = ButtonDefaults.buttonColors(
                containerColor = H18Colors.Primary,
                contentColor = H18Colors.OnPrimary,
                disabledContainerColor = H18Colors.Border,
                disabledContentColor = H18Colors.TextSecondary
            ),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.SystemUpdate, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(H18Spacing.xs))
            Text("Tải & cài $title")
        }
    }
}
