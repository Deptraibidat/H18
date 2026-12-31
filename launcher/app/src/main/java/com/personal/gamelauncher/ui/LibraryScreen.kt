package com.personal.gamelauncher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.personal.gamelauncher.bridge.PcRuntimeStatus
import com.personal.gamelauncher.data.GameConfigEntity
import com.personal.gamelauncher.data.GameEntity
import com.personal.gamelauncher.importer.ImportProgress

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    games: List<GameEntity>,
    configs: Map<String, GameConfigEntity>,
    pcRuntimeStatus: PcRuntimeStatus,
    hasAllFilesAccess: Boolean,
    importProgress: ImportProgress,
    onRequestStorageAccess: () -> Unit,
    onAddFromFolder: () -> Unit,
    onAddFromArchive: () -> Unit,
    onCancelImport: () -> Unit,
    onDismissImportResult: () -> Unit,
    onPlayGame: (GameEntity) -> Unit,
    onOpenConfig: (GameEntity) -> Unit,
    onOpenLogs: (String?) -> Unit,
    onOpenUpdater: () -> Unit,
    showLockAction: Boolean = false,
    onLockNow: () -> Unit = {},
    onDeleteGame: (GameEntity, Boolean) -> Unit
) {
    var showAddSheet by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<GameEntity?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = {
                    Column {
                        Text(
                            text = "Game Launcher",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (pcRuntimeStatus.installed) {
                                "PC Runtime v${pcRuntimeStatus.versionName ?: "?"} · Sẵn sàng"
                            } else {
                                "Chưa cài PC Runtime"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (pcRuntimeStatus.installed) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.error
                            }
                        )
                    }
                },
                actions = {
                    if (showLockAction) {
                        IconButton(onClick = onLockNow) {
                            Icon(Icons.Default.Lock, contentDescription = "Khóa app")
                        }
                    }
                    IconButton(onClick = onOpenUpdater) {
                        Icon(Icons.Default.SystemUpdate, contentDescription = "Cập nhật")
                    }
                    IconButton(onClick = { onOpenLogs(null) }) {
                        Icon(Icons.Default.Description, contentDescription = "Xem log")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddSheet = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(Icons.Default.Add, contentDescription = "Thêm game")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            if (!hasAllFilesAccess) {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Cần quyền truy cập tất cả tệp", fontWeight = FontWeight.SemiBold)
                            Text(
                                "Giúp đọc thẳng thư mục game Unity dung lượng lớn với tốc độ tối đa.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = onRequestStorageAccess) { Text("Cấp quyền") }
                    }
                }
            }

            if (importProgress.active || importProgress.error != null || importProgress.completedGameTitle != null) {
                ImportStatusCard(
                    progress = importProgress,
                    onCancel = onCancelImport,
                    onDismiss = onDismissImportResult
                )
                Spacer(Modifier.height(12.dp))
            }

            if (games.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "Thư viện trống",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Bấm nút + để thêm game Unity từ thư mục hoặc file nén (.zip / .7z / .rar).",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 88.dp)
                ) {
                    items(games, key = { it.id }) { game ->
                        GameCard(
                            game = game,
                            config = configs[game.id],
                            onPlay = { onPlayGame(game) },
                            onConfig = { onOpenConfig(game) },
                            onLogs = { onOpenLogs(game.id) },
                            onDelete = { deleteTarget = game }
                        )
                    }
                }
            }
        }
    }

    if (showAddSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAddSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Text(
                    "Thêm game mới",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = {
                        showAddSheet = false
                        onAddFromFolder()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Từ thư mục đã giải nén")
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        showAddSheet = false
                        onAddFromArchive()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Archive, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Từ file nén (.zip / .7z / .rar)")
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Xóa game khỏi thư viện?") },
            text = { Text("Bạn muốn chỉ gỡ \"${target.title}\" khỏi danh sách hay xóa luôn cả thư mục game trên máy?") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteGame(target, false)
                    deleteTarget = null
                }) { Text("Chỉ gỡ khỏi DS") }
            },
            dismissButton = {
                TextButton(onClick = {
                    onDeleteGame(target, true)
                    deleteTarget = null
                }) { Text("Xóa cả file", color = MaterialTheme.colorScheme.error) }
            }
        )
    }
}

@Composable
private fun ImportStatusCard(
    progress: ImportProgress,
    onCancel: () -> Unit,
    onDismiss: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = when {
                        progress.active -> progress.stage.ifEmpty { "Đang giải nén..." }
                        progress.error != null -> "Lỗi nhập game"
                        else -> "Đã thêm: ${progress.completedGameTitle}"
                    },
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                    color = when {
                        progress.error != null -> MaterialTheme.colorScheme.error
                        progress.completedGameTitle != null -> MaterialTheme.colorScheme.secondary
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                )
                if (progress.active) {
                    TextButton(onClick = onCancel) { Text("Hủy") }
                } else {
                    TextButton(onClick = onDismiss) { Text("Đóng") }
                }
            }
            if (progress.active) {
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                val mb = progress.bytesExtracted / (1024 * 1024)
                Text(
                    text = "${progress.entriesExtracted} mục · $mb MB · ${progress.currentEntry}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            } else if (progress.error != null) {
                Text(
                    text = progress.error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun GameCard(
    game: GameEntity,
    config: GameConfigEntity?,
    onPlay: () -> Unit,
    onConfig: () -> Unit,
    onLogs: () -> Unit,
    onDelete: () -> Unit
) {
    val engineLabel = when (game.engine) {
        "UNITY_MONO" -> "Unity Mono"
        "UNITY_IL2CPP" -> "Unity IL2CPP"
        "RENPY_7" -> "Ren'Py 7"
        "RENPY_8" -> "Ren'Py 8"
        else -> "PC Game"
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = game.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = engineLabel,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        if (config != null) {
                            Text(
                                text = "${config.resolution} · ${config.graphicsDriver.uppercase()} · DXVK ${config.dxvkVersion}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.align(Alignment.CenterVertically)
                            )
                        }
                    }
                }
                Button(
                    onClick = onPlay,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Chơi")
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AssistChip(
                    onClick = onConfig,
                    label = { Text("Cấu hình") },
                    leadingIcon = { Icon(Icons.Default.Settings, null, Modifier.size(16.dp)) },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                )
                Spacer(Modifier.width(8.dp))
                AssistChip(
                    onClick = onLogs,
                    label = { Text("Log") },
                    leadingIcon = { Icon(Icons.Default.Description, null, Modifier.size(16.dp)) },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                )
                Spacer(Modifier.width(4.dp))
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Default.DeleteOutline,
                        contentDescription = "Xóa",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
