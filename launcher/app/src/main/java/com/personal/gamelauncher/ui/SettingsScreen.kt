package com.personal.gamelauncher.ui

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.personal.gamelauncher.BuildConfig
import com.personal.gamelauncher.CopyrightNotice
import com.personal.gamelauncher.bridge.GitHubLogUploader
import com.personal.gamelauncher.bridge.H18DebugHttpServer
import com.personal.gamelauncher.bridge.McpLogBridge
import com.personal.gamelauncher.bridge.PcRuntimeLauncher
import com.personal.gamelauncher.bridge.PcRuntimeStatus
import com.personal.gamelauncher.bridge.StorageFolderOpener
import com.personal.gamelauncher.updater.GameProfileSync
import com.personal.gamelauncher.updater.GitHubUpdater
import kotlinx.coroutines.launch

/**
 * Settings screen showing ONLY real, implemented capabilities of H18 Player.
 * Deliberately excludes unimplemented controls (PIN/biometric lock, launcher-side overlay sliders).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    pcRuntimeStatus: PcRuntimeStatus,
    hasAllFilesAccess: Boolean,
    onRequestStorageAccess: () -> Unit,
    onOpenUpdater: () -> Unit,
    onOpenLogs: () -> Unit,
    onSyncMcpLogs: () -> Unit = {},
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var autoCheck by remember { mutableStateOf(GitHubUpdater.isAutoCheckEnabled(context)) }
    var cachedProfiles by remember { mutableStateOf(GameProfileSync.loadCached(context)) }
    var profileSyncStatus by remember { mutableStateOf<String?>(null) }
    var syncingProfiles by remember { mutableStateOf(false) }
    var logRepo by remember { mutableStateOf(GitHubLogUploader.getLogRepo(context)) }
    var logPat by remember { mutableStateOf(GitHubLogUploader.getPat(context)) }
    var showPat by remember { mutableStateOf(false) }
    var redactTitle by remember { mutableStateOf(GitHubLogUploader.isRedactGameTitle(context)) }
    var mcpMirrorEnabled by remember { mutableStateOf(McpLogBridge.isMirrorEnabled(context)) }
    var mcpLanEnabled by remember { mutableStateOf(McpLogBridge.isLanServerEnabled(context)) }
    val mcpLanIp = remember(mcpLanEnabled) { McpLogBridge.getLocalLanIpAddress() }
    val mcpLanPort = remember { McpLogBridge.getLanPort(context) }
    val mcpMirrorPath = remember { McpLogBridge.defaultMirrorDir().absolutePath }
    var savedNote by remember { mutableStateOf<String?>(null) }
    var showCopyrightDialog by remember { mutableStateOf(false) }
    val extractedGamesPath = remember { StorageFolderOpener.defaultExtractedGamesDir().absolutePath }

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

    val switchColors = SwitchDefaults.colors(
        checkedThumbColor = H18Colors.OnPrimary,
        checkedTrackColor = H18Colors.Primary,
        uncheckedThumbColor = H18Colors.TextSecondary,
        uncheckedTrackColor = H18Colors.Background,
        uncheckedBorderColor = H18Colors.Border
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
                    title = {
                        Text("Cài đặt", style = MaterialTheme.typography.titleLarge)
                    }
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
            // Runtime & Storage
            H18SectionHeader("H18 PC Runtime & Quyền")
            H18Card(
                modifier = Modifier.fillMaxWidth(),
                borderColor = if (pcRuntimeStatus.installed) H18Colors.Border else H18Colors.Error
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(H18Spacing.sm)
                ) {
                    Icon(
                        imageVector = if (pcRuntimeStatus.installed) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = if (pcRuntimeStatus.installed) H18Colors.AccentLight else H18Colors.Error,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(Modifier.weight(1f)) {
                        Text("H18 PC Runtime", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = if (pcRuntimeStatus.installed) {
                                "v${pcRuntimeStatus.versionName ?: "?"} (code ${pcRuntimeStatus.versionCode}) · ${PcRuntimeLauncher.PC_RUNTIME_PACKAGE}"
                            } else {
                                "Chưa cài đặt (${PcRuntimeLauncher.PC_RUNTIME_PACKAGE})"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = if (pcRuntimeStatus.installed) H18Colors.TextSecondary else H18Colors.Error
                        )
                    }
                }
                Spacer(Modifier.height(H18Spacing.xs))
                Text(
                    text = "Dùng package độc lập nên chạy song song an toàn với các app Winlator khác trên cùng thiết bị.",
                    style = MaterialTheme.typography.bodySmall,
                    color = H18Colors.TextSecondary
                )
            }

            H18Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(H18Spacing.sm)
                ) {
                    Icon(
                        Icons.Rounded.FolderOpen,
                        contentDescription = null,
                        tint = H18Colors.AccentLight,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(Modifier.weight(1f)) {
                        Text("Quyền truy cập tất cả tệp", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = if (hasAllFilesAccess) "Đã cấp quyền" else "Chưa cấp quyền đọc thư mục game lớn",
                            style = MaterialTheme.typography.bodySmall,
                            color = H18Colors.TextSecondary
                        )
                    }
                    if (!hasAllFilesAccess) {
                        OutlinedButton(
                            onClick = onRequestStorageAccess,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Cấp quyền", color = H18Colors.AccentLight)
                        }
                    }
                }
            }

            // Extracted folder path
            H18Card(modifier = Modifier.fillMaxWidth()) {
                Text("Thư mục lưu file giải nén", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(H18Spacing.xs))
                Text(
                    text = extractedGamesPath,
                    style = MaterialTheme.typography.labelSmall,
                    color = H18Colors.AccentLight,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(H18Colors.Background, RoundedCornerShape(8.dp))
                        .border(1.dp, H18Colors.Border, RoundedCornerShape(8.dp))
                        .padding(H18Spacing.sm)
                )
                Spacer(Modifier.height(H18Spacing.xs))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(H18Spacing.xs)
                ) {
                    OutlinedButton(
                        onClick = {
                            StorageFolderOpener.openFolder(context, extractedGamesPath)
                                .onSuccess { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() }
                                .onFailure { err -> Toast.makeText(context, "Không mở được thư mục: ${err.message}", Toast.LENGTH_LONG).show() }
                        },
                        border = BorderStroke(1.dp, H18Colors.Primary),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.FolderOpen, null, tint = H18Colors.AccentLight, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(H18Spacing.xxs))
                        Text("Mở thư mục", color = H18Colors.AccentLight)
                    }
                    OutlinedButton(
                        onClick = {
                            StorageFolderOpener.copyPathToClipboard(context, extractedGamesPath)
                            Toast.makeText(context, "Đã sao chép đường dẫn", Toast.LENGTH_SHORT).show()
                        },
                        border = BorderStroke(1.dp, H18Colors.Border),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, null, tint = H18Colors.TextPrimary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(H18Spacing.xxs))
                        Text("Chép path", color = H18Colors.TextPrimary)
                    }
                }
            }

            // Updater
            H18SectionHeader("Cập nhật")
            H18Card(modifier = Modifier.fillMaxWidth(), onClick = onOpenUpdater) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(H18Spacing.sm)
                ) {
                    Icon(
                        Icons.Rounded.SystemUpdate,
                        contentDescription = null,
                        tint = H18Colors.AccentLight,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(Modifier.weight(1f)) {
                        Text("Cập nhật từ GitHub", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "H18 Player v${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE}) · ${GitHubUpdater.getRepo(context)}",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = H18Colors.TextSecondary
                        )
                    }
                    Icon(
                        Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = H18Colors.TextSecondary
                    )
                }
            }

            H18Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(H18Spacing.sm)
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Tự kiểm tra khi mở app", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Mặc định tắt. Không tự tải hoặc cài ngầm.",
                            style = MaterialTheme.typography.bodySmall,
                            color = H18Colors.TextSecondary
                        )
                    }
                    Switch(
                        checked = autoCheck,
                        colors = switchColors,
                        onCheckedChange = {
                            autoCheck = it
                            GitHubUpdater.setAutoCheckEnabled(context, it)
                        }
                    )
                }
            }

            H18Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(H18Spacing.sm)
                ) {
                    Icon(
                        Icons.Rounded.Sync,
                        contentDescription = null,
                        tint = H18Colors.AccentLight,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(Modifier.weight(1f)) {
                        Text("Hồ sơ cấu hình game", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = if (cachedProfiles != null) {
                                "${cachedProfiles!!.profiles.size} hồ sơ · cập nhật ${cachedProfiles!!.updatedAt.take(10)}"
                            } else {
                                "Chưa đồng bộ game-profiles.json từ GitHub Pages"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = H18Colors.TextSecondary
                        )
                    }
                    OutlinedButton(
                        enabled = !syncingProfiles,
                        onClick = {
                            syncingProfiles = true
                            profileSyncStatus = "Đang đồng bộ..."
                            scope.launch {
                                GameProfileSync.syncFromGitHub(context)
                                    .onSuccess {
                                        cachedProfiles = it
                                        profileSyncStatus = "Đã cập nhật ${it.profiles.size} hồ sơ cấu hình."
                                    }
                                    .onFailure {
                                        profileSyncStatus = "Đồng bộ lỗi: ${it.message}"
                                    }
                                syncingProfiles = false
                            }
                        },
                        border = BorderStroke(1.dp, H18Colors.Border),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(if (syncingProfiles) "..." else "Đồng bộ", color = H18Colors.AccentLight)
                    }
                }
                if (!profileSyncStatus.isNullOrBlank()) {
                    Spacer(Modifier.height(H18Spacing.xxs))
                    Text(
                        text = profileSyncStatus.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = H18Colors.AccentLight
                    )
                }
            }

            // MCP Direct Log Reader (Option A: Local mirror + read-only LAN HTTP API)
            H18SectionHeader("MCP Đọc Log Trực Tiếp")
            H18Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(H18Spacing.xs)
                ) {
                    Icon(
                        Icons.Rounded.Terminal,
                        contentDescription = null,
                        tint = H18Colors.AccentLight,
                        modifier = Modifier.size(18.dp)
                    )
                    Text("Đọc thẳng từ máy, không cần gửi GitHub", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(H18Spacing.xs))
                Text(
                    text = "Xuất bản sao đầy đủ vào thư mục chung để MCP trên PC đọc qua USB ADB hoặc Wi-Fi nội bộ (chỉ GET, chỉ mạng LAN).",
                    style = MaterialTheme.typography.bodySmall,
                    color = H18Colors.TextSecondary
                )
                Spacer(Modifier.height(H18Spacing.sm))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Xuất bản sao log cho MCP", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = mcpMirrorPath,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = H18Colors.TextSecondary
                        )
                    }
                    Switch(
                        checked = mcpMirrorEnabled,
                        colors = switchColors,
                        onCheckedChange = {
                            mcpMirrorEnabled = it
                            McpLogBridge.setMirrorEnabled(context, it)
                        }
                    )
                }
                Spacer(Modifier.height(H18Spacing.xs))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Mở API đọc log qua Wi-Fi LAN", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = if (mcpLanEnabled) {
                                if (mcpLanIp != null) "http://$mcpLanIp:$mcpLanPort" else "Chưa có IP Wi-Fi (vẫn đọc được qua USB ADB)"
                            } else {
                                "Đã tắt API LAN"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = if (mcpLanEnabled && mcpLanIp != null) H18Colors.AccentLight else H18Colors.TextSecondary
                        )
                    }
                    Switch(
                        checked = mcpLanEnabled,
                        colors = switchColors,
                        onCheckedChange = {
                            mcpLanEnabled = it
                            McpLogBridge.setLanServerEnabled(context, it)
                            if (it) {
                                H18DebugHttpServer.start(context)
                                    .onSuccess { p -> Toast.makeText(context, "Đã mở API MCP cổng $p", Toast.LENGTH_SHORT).show() }
                                    .onFailure { e -> Toast.makeText(context, "Không mở được cổng: ${e.message}", Toast.LENGTH_LONG).show() }
                            } else {
                                H18DebugHttpServer.stop()
                            }
                        }
                    )
                }
                Spacer(Modifier.height(H18Spacing.xs))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(H18Spacing.xs)
                ) {
                    OutlinedButton(
                        onClick = onSyncMcpLogs,
                        border = BorderStroke(1.dp, H18Colors.Primary),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Sync, null, tint = H18Colors.AccentLight, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(H18Spacing.xxs))
                        Text("Đồng bộ log ngay", color = H18Colors.AccentLight)
                    }
                    OutlinedButton(
                        enabled = mcpLanEnabled && mcpLanIp != null,
                        onClick = {
                            val url = "http://$mcpLanIp:$mcpLanPort"
                            StorageFolderOpener.copyPathToClipboard(context, url)
                            Toast.makeText(context, "Đã chép URL: $url", Toast.LENGTH_SHORT).show()
                        },
                        border = BorderStroke(1.dp, H18Colors.Border),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, null, tint = H18Colors.TextPrimary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(H18Spacing.xxs))
                        Text("Chép URL", color = H18Colors.TextPrimary)
                    }
                }
            }

            // GitHub Issues Log Uploader
            H18SectionHeader("Gửi log lên GitHub Issues")
            H18Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(H18Spacing.xs)
                ) {
                    Icon(
                        Icons.Rounded.CloudUpload,
                        contentDescription = null,
                        tint = H18Colors.AccentLight,
                        modifier = Modifier.size(18.dp)
                    )
                    Text("Báo lỗi không cần bật PC 24/7", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(H18Spacing.xs))
                Text(
                    text = "Không có token nào nhúng sẵn trong APK. Để trống PAT thì app sẽ chép log vào Clipboard và mở trang tạo Issue trên GitHub.",
                    style = MaterialTheme.typography.bodySmall,
                    color = H18Colors.TextSecondary
                )
                Spacer(Modifier.height(H18Spacing.sm))
                OutlinedTextField(
                    value = logRepo,
                    onValueChange = {
                        logRepo = it
                        GitHubLogUploader.setLogRepo(context, it)
                        savedNote = "Đã lưu repo gửi log."
                    },
                    label = { Text("Repo nhận Issue (owner/repo)") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(H18Spacing.xs))
                OutlinedTextField(
                    value = logPat,
                    onValueChange = {
                        logPat = it
                        GitHubLogUploader.setPat(context, it)
                        savedNote = if (it.isBlank()) "Đã xóa PAT (dùng chế độ mở trình duyệt)." else "Đã lưu PAT cục bộ trên máy."
                    },
                    label = { Text("Fine-grained PAT cá nhân (tùy chọn)") },
                    placeholder = { Text("github_pat_...") },
                    singleLine = true,
                    visualTransformation = if (showPat) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPat = !showPat }) {
                            Icon(
                                imageVector = if (showPat) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showPat) "Ẩn token" else "Hiện token",
                                tint = H18Colors.TextSecondary
                            )
                        }
                    },
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(H18Spacing.xs))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Ẩn tên game khi gửi", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "Thay tên game bằng [REDACTED_GAME] khi đăng lên repo công khai.",
                            style = MaterialTheme.typography.bodySmall,
                            color = H18Colors.TextSecondary
                        )
                    }
                    Switch(
                        checked = redactTitle,
                        colors = switchColors,
                        onCheckedChange = {
                            redactTitle = it
                            GitHubLogUploader.setRedactGameTitle(context, it)
                        }
                    )
                }
                if (!savedNote.isNullOrBlank()) {
                    Spacer(Modifier.height(H18Spacing.xxs))
                    Text(
                        text = savedNote.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = H18Colors.AccentLight
                    )
                }
            }

            // Logs shortcut
            H18SectionHeader("Nhật ký chạy")
            H18Card(modifier = Modifier.fillMaxWidth(), onClick = onOpenLogs) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(H18Spacing.sm)
                ) {
                    Icon(
                        Icons.Rounded.Description,
                        contentDescription = null,
                        tint = H18Colors.AccentLight,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(Modifier.weight(1f)) {
                        Text("Mở trình xem log", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Lọc lỗi, xuất file, gửi GitHub Issues hoặc LAN PC dự phòng.",
                            style = MaterialTheme.typography.bodySmall,
                            color = H18Colors.TextSecondary
                        )
                    }
                    Icon(
                        Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = H18Colors.TextSecondary
                    )
                }
            }

            // Read-only note about controls
            H18SectionHeader("Điều khiển ảo")
            H18Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(H18Spacing.sm)
                ) {
                    Icon(
                        Icons.Rounded.SportsEsports,
                        contentDescription = null,
                        tint = H18Colors.TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(H18Spacing.xxs)) {
                        Text("Chỉnh trực tiếp trong H18 PC Runtime", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Chế độ cảm ứng (Touchpad / Chạm trực tiếp / 3D Raw), độ mờ, kích thước nút ảo và bố cục kéo-thả nằm ngay trên overlay khi đang chạy game trong H18 PC Runtime.",
                            style = MaterialTheme.typography.bodySmall,
                            color = H18Colors.TextSecondary
                        )
                        Row(
                            modifier = Modifier
                                .padding(top = H18Spacing.xxs)
                                .background(H18Colors.Background, RoundedCornerShape(6.dp))
                                .border(1.dp, H18Colors.Border, RoundedCornerShape(6.dp))
                                .padding(horizontal = H18Spacing.xs, vertical = H18Spacing.xxs)
                        ) {
                            Text(
                                text = "Launcher chưa lưu độ mờ/kích thước riêng",
                                style = MaterialTheme.typography.labelSmall,
                                color = H18Colors.TextSecondary
                            )
                        }
                    }
                }
            }

            // Copyright & Protection
            H18SectionHeader("Bản quyền & Bảo vệ")
            H18Card(
                modifier = Modifier.fillMaxWidth(),
                borderColor = H18Colors.Primary
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(H18Spacing.xs)
                ) {
                    Icon(
                        Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = H18Colors.AccentLight,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(CopyrightNotice.HEADER, style = MaterialTheme.typography.titleSmall)
                }
                Spacer(Modifier.height(H18Spacing.xs))
                Text(
                    text = CopyrightNotice.SHORT_NOTICE,
                    style = MaterialTheme.typography.bodySmall,
                    color = H18Colors.TextSecondary
                )
                Spacer(Modifier.height(H18Spacing.xs))
                OutlinedButton(
                    onClick = { showCopyrightDialog = true },
                    border = BorderStroke(1.dp, H18Colors.Border),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Xem toàn văn bản quyền & cảnh báo AI", color = H18Colors.AccentLight)
                }
            }

            Spacer(Modifier.height(H18Spacing.md))
            Text(
                text = "© 2026 Deptribidat · H18 Player v${BuildConfig.VERSION_NAME} · Nghiêm cấm phân phối lại, dịch ngược & sao chép bằng AI.",
                style = MaterialTheme.typography.bodySmall,
                color = H18Colors.TextSecondary
            )
            Spacer(Modifier.height(H18Spacing.lg))
        }
    }

    if (showCopyrightDialog) {
        AlertDialog(
            onDismissRequest = { showCopyrightDialog = false },
            containerColor = H18Colors.Surface,
            titleContentColor = H18Colors.TextPrimary,
            textContentColor = H18Colors.TextPrimary,
            title = { Text("Bản quyền ${CopyrightNotice.OWNER}", style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        text = CopyrightNotice.FULL_NOTICE,
                        style = MaterialTheme.typography.bodySmall,
                        color = H18Colors.TextPrimary
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showCopyrightDialog = false }) {
                    Text("Đã hiểu", color = H18Colors.AccentLight)
                }
            }
        )
    }
}
