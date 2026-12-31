package com.personal.gamelauncher.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Environment
import android.widget.Toast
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedSession by remember(logs) { mutableStateOf(logs.firstOrNull()) }
    var search by remember { mutableStateOf("") }
    var errorsOnly by remember { mutableStateOf(false) }
    var serverUrl by remember { mutableStateOf(LocalLogUploader.getServerUrl(context)) }
    var autoUpload by remember { mutableStateOf(LocalLogUploader.isAutoUploadOnCrash(context)) }
    var uploadStatus by remember { mutableStateOf<String?>(null) }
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
                title = { Text("Nhật ký chạy (Logs)", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = {
                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cb.setPrimaryClip(ClipData.newPlainText("game_log", filteredText))
                        Toast.makeText(context, "Đã sao chép log", Toast.LENGTH_SHORT).show()
                    }) { Icon(Icons.Default.ContentCopy, contentDescription = "Sao chép") }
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
                    }) { Icon(Icons.Default.Download, contentDescription = "Xuất file .log") }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = serverUrl,
                            onValueChange = {
                                serverUrl = it
                                LocalLogUploader.setServerUrl(context, it)
                            },
                            label = { Text("Log Server (PC LAN)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Tự gửi", style = MaterialTheme.typography.labelSmall)
                            Spacer(Modifier.width(4.dp))
                            Switch(
                                checked = autoUpload,
                                onCheckedChange = {
                                    autoUpload = it
                                    LocalLogUploader.setAutoUploadOnCrash(context, it)
                                }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            enabled = !uploading,
                            onClick = {
                                uploading = true
                                uploadStatus = "Đang kiểm tra kết nối..."
                                scope.launch {
                                    val res = LocalLogUploader.testConnection(serverUrl)
                                    uploadStatus = res.getOrElse { "Lỗi: ${it.message}" }
                                    uploading = false
                                }
                            }
                        ) { Text("Test") }
                        Button(
                            enabled = !uploading,
                            onClick = {
                                uploading = true
                                uploadStatus = "Đang gửi log lên PC..."
                                scope.launch {
                                    val game = selectedSession?.let { gamesMap[it.gameId] }
                                    val cfg = selectedSession?.let { configsMap[it.gameId] }
                                    val bundle = LocalLogUploader.buildDiagnosticBundle(
                                        context, selectedSession, game, cfg, fullText
                                    )
                                    val res = LocalLogUploader.uploadLog(serverUrl, bundle)
                                    uploadStatus = res.getOrElse { "Gửi lỗi: ${it.message}" }
                                    uploading = false
                                }
                            }
                        ) {
                            Icon(Icons.Default.CloudUpload, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Gửi log lên PC")
                        }
                    }
                    if (!uploadStatus.isNullOrBlank()) {
                        Text(uploadStatus ?: "", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                    }
                }
            }

            if (logs.isEmpty()) {
                Text(
                    "Chưa có phiên chạy nào được ghi lại.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 24.dp)
                )
                return@Column
            }

            val fmt = remember { SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault()) }
            LazyColumn(
                modifier = Modifier.fillMaxWidth().height(150.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(logs, key = { it.sessionId }) { session ->
                    val isSelected = selectedSession?.sessionId == session.sessionId
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedSession = session },
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surface
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    gamesMap[session.gameId]?.title ?: session.gameId.take(8),
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    "${fmt.format(Date(session.startedAt))} · exit=${session.exitCode ?: "?"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (session.crashed) {
                                Text("LỖI", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Tìm từ khóa...") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = errorsOnly,
                    onClick = { errorsOnly = !errorsOnly },
                    label = { Text("Chỉ lỗi") }
                )
            }
            Spacer(Modifier.height(8.dp))
            Card(
                modifier = Modifier.fillMaxWidth().weight(1f).padding(bottom = 12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Text(
                    text = filteredText,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .horizontalScroll(rememberScrollState())
                        .padding(10.dp)
                )
            }
        }
    }
}
