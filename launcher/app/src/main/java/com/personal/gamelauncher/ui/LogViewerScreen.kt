package com.personal.gamelauncher.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Environment
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.gamelauncher.bridge.GitHubLogUploader
import com.personal.gamelauncher.bridge.LocalLogUploader
import com.personal.gamelauncher.data.GameConfigEntity
import com.personal.gamelauncher.data.GameEntity
import com.personal.gamelauncher.data.RunSessionLogEntity
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogViewerScreen(
    logs: List<RunSessionLogEntity>,
    gamesMap: Map<String, GameEntity>,
    configsMap: Map<String, GameConfigEntity> = emptyMap(),
    initialGameId: String? = null,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val visibleLogs = remember(logs, initialGameId) {
        if (initialGameId.isNullOrBlank()) logs else logs.filter { it.gameId == initialGameId }
    }
    var selectedSession by remember(visibleLogs) { mutableStateOf(visibleLogs.firstOrNull()) }
    var search by remember { mutableStateOf("") }
    var errorsOnly by remember { mutableStateOf(false) }
    var showLanSection by remember { mutableStateOf(false) }
    var serverUrl by remember { mutableStateOf(LocalLogUploader.getServerUrl(context)) }
    var autoUpload by remember { mutableStateOf(LocalLogUploader.isAutoUploadOnCrash(context)) }
    var uploadStatus by remember { mutableStateOf<String?>(null) }
    var uploadIsError by remember { mutableStateOf(false) }
    var uploading by remember { mutableStateOf(false) }

    val fullText = remember(selectedSession) {
        val file = selectedSession?.let { File(it.logFilePath) }
        if (file != null && file.isFile) {
            runCatching { file.readText() }.getOrDefault("Không đọc được file log.")
        } else {
            "Chưa có nội dung log."
        }
    }

    val filteredText = remember(fullText, search, errorsOnly) {
        val lines = fullText.lineSequence()
            .filter { line ->
                val matchesSearch = search.isBlank() || line.contains(search, ignoreCase = true)
                val matchesErr = !errorsOnly || line.contains("err", true) ||
                    line.contains("fatal", true) || line.contains("segv", true) ||
                    line.contains("exception", true) || line.contains("vk_error", true)
                matchesSearch && matchesErr
            }
            .toList()
        lines.joinToString("\n").ifEmpty { "(Không có dòng log phù hợp bộ lọc.)" }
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
                        navigationIconContentColor = H18Colors.TextPrimary,
                        actionIconContentColor = H18Colors.TextPrimary
                    ),
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Quay lại")
                        }
                    },
                    title = {
                        val title = initialGameId?.let { gamesMap[it]?.title }?.let { "Log: $it" } ?: "Nhật ký chạy"
                        Text(title, style = MaterialTheme.typography.titleLarge)
                    },
                    actions = {
                        IconButton(onClick = {
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cb.setPrimaryClip(ClipData.newPlainText("game_log", filteredText))
                            Toast.makeText(context, "Đã sao chép log", Toast.LENGTH_SHORT).show()
                        }) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Sao chép")
                        }
                        IconButton(onClick = {
                            runCatching {
                                val dir = File(
                                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                                    "GameLauncherLogs"
                                ).apply { mkdirs() }
                                val dst = File(dir, "log_${System.currentTimeMillis()}.log")
                                dst.writeText(fullText)
                                Toast.makeText(context, "Đã lưu: Downloads/GameLauncherLogs/${dst.name}", Toast.LENGTH_LONG).show()
                            }.onFailure {
                                Toast.makeText(context, "Lưu log lỗi: ${it.message}", Toast.LENGTH_LONG).show()
                            }
                        }) {
                            Icon(Icons.Rounded.Download, contentDescription = "Xuất file .log")
                        }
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
                .padding(horizontal = H18Spacing.md, vertical = H18Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(H18Spacing.xs)
        ) {
            // Primary uploader: GitHub Issues (no 24/7 PC needed)
            H18Card(modifier = Modifier.fillMaxWidth()) {
                val repo = GitHubLogUploader.getLogRepo(context)
                val pat = GitHubLogUploader.getPat(context)
                val redact = GitHubLogUploader.isRedactGameTitle(context)
                Button(
                    enabled = !uploading,
                    onClick = {
                        uploading = true
                        uploadIsError = false
                        uploadStatus = if (pat.isNotBlank()) "Đang tạo Issue trên $repo..." else "Đang chuẩn bị log..."
                        scope.launch {
                            val game = selectedSession?.let { gamesMap[it.gameId] }
                            val cfg = selectedSession?.let { configsMap[it.gameId] }
                            val bundle = LocalLogUploader.buildDiagnosticBundle(
                                context, selectedSession, game, cfg, fullText
                            )
                            val title = "[H18 Log] exit=${selectedSession?.exitCode ?: "?"} (${cfg?.graphicsDriver ?: "?"}/${cfg?.dxvkVersion ?: "?"})"
                            val body = GitHubLogUploader.prepareIssueBody(bundle, game?.title, redact)
                            val res = if (pat.isNotBlank()) {
                                GitHubLogUploader.uploadAsGitHubIssue(repo, pat, title, body)
                            } else {
                                GitHubLogUploader.openBrowserFallback(context, repo, title, body)
                            }
                            res.onSuccess {
                                uploadIsError = false
                                uploadStatus = it
                            }.onFailure {
                                uploadIsError = true
                                uploadStatus = "Gửi lỗi: ${it.message}"
                            }
                            uploading = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = H18Colors.Primary,
                        contentColor = H18Colors.OnPrimary,
                        disabledContainerColor = H18Colors.Border,
                        disabledContentColor = H18Colors.TextSecondary
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(H18Spacing.xs))
                    Text(
                        if (pat.isNotBlank()) "Gửi log lên GitHub Issue" else "Chép log & mở GitHub Issue"
                    )
                }

                Spacer(Modifier.height(H18Spacing.xxs))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showLanSection = !showLanSection }
                        .padding(vertical = H18Spacing.xxs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Tùy chọn nâng cao: PC LAN dự phòng",
                        style = MaterialTheme.typography.bodySmall,
                        color = H18Colors.TextSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = if (showLanSection) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = H18Colors.TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                if (showLanSection) {
                    Spacer(Modifier.height(H18Spacing.xxs))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(H18Spacing.xs)) {
                        OutlinedTextField(
                            value = serverUrl,
                            onValueChange = {
                                serverUrl = it
                                LocalLogUploader.setServerUrl(context, it)
                            },
                            label = { Text("Log Server (LAN)") },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.weight(1f)
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Tự gửi", style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.width(H18Spacing.xxs))
                            Switch(
                                checked = autoUpload,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = H18Colors.OnPrimary,
                                    checkedTrackColor = H18Colors.Primary,
                                    uncheckedThumbColor = H18Colors.TextSecondary,
                                    uncheckedTrackColor = H18Colors.Background,
                                    uncheckedBorderColor = H18Colors.Border
                                ),
                                onCheckedChange = {
                                    autoUpload = it
                                    LocalLogUploader.setAutoUploadOnCrash(context, it)
                                }
                            )
                        }
                    }
                    Spacer(Modifier.height(H18Spacing.xs))
                    Row(horizontalArrangement = Arrangement.spacedBy(H18Spacing.xs)) {
                        OutlinedButton(
                            enabled = !uploading,
                            border = BorderStroke(1.dp, H18Colors.Border),
                            shape = RoundedCornerShape(8.dp),
                            onClick = {
                                uploading = true
                                uploadStatus = "Đang kiểm tra kết nối LAN..."
                                uploadIsError = false
                                scope.launch {
                                    val res = LocalLogUploader.testConnection(serverUrl)
                                    res.onSuccess {
                                        uploadIsError = false
                                        uploadStatus = it
                                    }.onFailure {
                                        uploadIsError = true
                                        uploadStatus = "Lỗi: ${it.message}"
                                    }
                                    uploading = false
                                }
                            }
                        ) { Text("Test LAN", color = H18Colors.AccentLight) }
                        OutlinedButton(
                            enabled = !uploading,
                            border = BorderStroke(1.dp, H18Colors.Border),
                            shape = RoundedCornerShape(8.dp),
                            onClick = {
                                uploading = true
                                uploadStatus = "Đang gửi log lên PC LAN..."
                                uploadIsError = false
                                scope.launch {
                                    val game = selectedSession?.let { gamesMap[it.gameId] }
                                    val cfg = selectedSession?.let { configsMap[it.gameId] }
                                    val bundle = LocalLogUploader.buildDiagnosticBundle(
                                        context, selectedSession, game, cfg, fullText
                                    )
                                    val res = LocalLogUploader.uploadLog(serverUrl, bundle)
                                    res.onSuccess {
                                        uploadIsError = false
                                        uploadStatus = it
                                    }.onFailure {
                                        uploadIsError = true
                                        uploadStatus = "Gửi lỗi: ${it.message}"
                                    }
                                    uploading = false
                                }
                            }
                        ) { Text("Gửi lên PC", color = H18Colors.TextPrimary) }
                    }
                }

                if (!uploadStatus.isNullOrBlank()) {
                    Spacer(Modifier.height(H18Spacing.xs))
                    Text(
                        text = uploadStatus.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (uploadIsError) H18Colors.Error else H18Colors.AccentLight
                    )
                }
            }

            if (visibleLogs.isEmpty()) {
                Text(
                    "Chưa có phiên chạy nào được ghi lại.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = H18Colors.TextSecondary,
                    modifier = Modifier.padding(top = H18Spacing.md)
                )
                return@Column
            }

            val fmt = remember { SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault()) }
            LazyColumn(
                modifier = Modifier.fillMaxWidth().height(136.dp),
                verticalArrangement = Arrangement.spacedBy(H18Spacing.xs)
            ) {
                items(visibleLogs, key = { it.sessionId }) { session ->
                    val isSelected = selectedSession?.sessionId == session.sessionId
                    Surface(
                        modifier = Modifier.fillMaxWidth().clickable { selectedSession = session },
                        shape = RoundedCornerShape(8.dp),
                        color = H18Colors.Surface,
                        border = BorderStroke(
                            1.dp,
                            when {
                                isSelected -> H18Colors.Primary
                                session.crashed -> H18Colors.Error
                                else -> H18Colors.Border
                            }
                        ),
                        tonalElevation = 0.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = H18Spacing.sm, vertical = H18Spacing.xs),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    gamesMap[session.gameId]?.title ?: session.gameId.take(8),
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    "${fmt.format(Date(session.startedAt))} · exit=${session.exitCode ?: "?"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = H18Colors.TextSecondary
                                )
                            }
                            if (session.crashed) {
                                Text(
                                    "LỖI",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = H18Colors.Error
                                )
                            }
                        }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(H18Spacing.xs)) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Tìm từ khóa...", color = H18Colors.TextSecondary) },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.weight(1f)
                )
                H18FilterPill(
                    label = "Chỉ lỗi",
                    selected = errorsOnly,
                    onClick = { errorsOnly = !errorsOnly }
                )
            }

            Surface(
                modifier = Modifier.fillMaxWidth().weight(1f).padding(bottom = H18Spacing.xs),
                shape = RoundedCornerShape(8.dp),
                color = H18Colors.Surface,
                border = BorderStroke(1.dp, H18Colors.Border),
                tonalElevation = 0.dp
            ) {
                Text(
                    text = filteredText,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    color = H18Colors.TextPrimary,
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .horizontalScroll(rememberScrollState())
                        .padding(H18Spacing.sm)
                )
            }
        }
    }
}
