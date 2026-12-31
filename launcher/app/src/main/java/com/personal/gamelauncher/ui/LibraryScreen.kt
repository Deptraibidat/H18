package com.personal.gamelauncher.ui

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VideogameAsset
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.personal.gamelauncher.bridge.PcRuntimeStatus
import com.personal.gamelauncher.bridge.StorageFolderOpener
import com.personal.gamelauncher.data.GameConfigEntity
import com.personal.gamelauncher.data.GameEntity
import com.personal.gamelauncher.importer.ImportProgress

private enum class LibraryFilter(val label: String) {
    ALL("Tất cả"),
    UNITY("Unity"),
    RENPY("Ren'Py")
}

private enum class LibrarySort(val label: String) {
    LAST_PLAYED("Chơi gần đây"),
    TITLE("Tên A–Z"),
    NEWEST("Mới thêm")
}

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
    onOpenSettings: () -> Unit
) {
    var showAddSheet by remember { mutableStateOf(false) }
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(LibraryFilter.ALL) }
    var sortMode by remember { mutableStateOf(LibrarySort.LAST_PLAYED) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }

    val filteredGames = remember(games, selectedFilter, searchQuery, sortMode) {
        val byEngine = games.filter { g ->
            when (selectedFilter) {
                LibraryFilter.ALL -> true
                LibraryFilter.UNITY -> g.engine.startsWith("UNITY") || g.engine == "PC_OTHER"
                LibraryFilter.RENPY -> g.engine.startsWith("RENPY")
            }
        }
        val byQuery = if (searchQuery.isBlank()) {
            byEngine
        } else {
            byEngine.filter { it.title.contains(searchQuery.trim(), ignoreCase = true) }
        }
        when (sortMode) {
            LibrarySort.LAST_PLAYED -> byQuery.sortedWith(
                compareByDescending<GameEntity> { it.lastPlayedAt ?: 0L }
                    .thenByDescending { it.createdAt }
            )
            LibrarySort.TITLE -> byQuery.sortedBy { it.title.lowercase() }
            LibrarySort.NEWEST -> byQuery.sortedByDescending { it.createdAt }
        }
    }

    Scaffold(
        containerColor = H18Colors.Background,
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = H18Colors.SurfaceGlass,
                        titleContentColor = H18Colors.TextPrimary,
                        actionIconContentColor = H18Colors.TextPrimary
                    ),
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(H18Spacing.xs)
                        ) {
                            H18Mark(size = 24.dp)
                            Text(
                                text = "H18 Player",
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            searchOpen = !searchOpen
                            if (!searchOpen) searchQuery = ""
                        }) {
                            Icon(
                                imageVector = if (searchOpen) Icons.Rounded.Close else Icons.Rounded.Search,
                                contentDescription = "Tìm game"
                            )
                        }
                        Box {
                            IconButton(onClick = { showSortMenu = true }) {
                                Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = "Sắp xếp")
                            }
                            DropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false },
                                containerColor = H18Colors.Surface
                            ) {
                                LibrarySort.entries.forEach { mode ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = mode.label,
                                                color = if (sortMode == mode) H18Colors.AccentLight else H18Colors.TextPrimary
                                            )
                                        },
                                        onClick = {
                                            sortMode = mode
                                            showSortMenu = false
                                        }
                                    )
                                }
                            }
                        }
                        Box {
                            IconButton(onClick = { showOverflowMenu = true }) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = "Menu")
                            }
                            DropdownMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false },
                                containerColor = H18Colors.Surface
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Cài đặt", color = H18Colors.TextPrimary) },
                                    leadingIcon = { Icon(Icons.Rounded.Settings, null, tint = H18Colors.AccentLight) },
                                    onClick = {
                                        showOverflowMenu = false
                                        onOpenSettings()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Cập nhật", color = H18Colors.TextPrimary) },
                                    leadingIcon = { Icon(Icons.Rounded.SystemUpdate, null, tint = H18Colors.AccentLight) },
                                    onClick = {
                                        showOverflowMenu = false
                                        onOpenUpdater()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Nhật ký chạy", color = H18Colors.TextPrimary) },
                                    leadingIcon = { Icon(Icons.Rounded.Description, null, tint = H18Colors.AccentLight) },
                                    onClick = {
                                        showOverflowMenu = false
                                        onOpenLogs(null)
                                    }
                                )
                            }
                        }
                    }
                )
                HorizontalDivider(thickness = 1.dp, color = H18Colors.Border)
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddSheet = true },
                containerColor = H18Colors.Primary,
                contentColor = H18Colors.OnPrimary,
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Thêm game")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = H18Spacing.md)
        ) {
            Spacer(Modifier.height(H18Spacing.sm))

            if (searchOpen) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Tìm theo tên game...", color = H18Colors.TextSecondary) },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Rounded.Search, null, tint = H18Colors.TextSecondary) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = H18Colors.Primary,
                        unfocusedBorderColor = H18Colors.Border,
                        cursorColor = H18Colors.Primary,
                        focusedTextColor = H18Colors.TextPrimary,
                        unfocusedTextColor = H18Colors.TextPrimary,
                        focusedContainerColor = H18Colors.Surface,
                        unfocusedContainerColor = H18Colors.Surface
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(H18Spacing.xs))
            }

            // Filter pills row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(H18Spacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LibraryFilter.entries.forEach { filter ->
                    H18FilterPill(
                        label = filter.label,
                        selected = selectedFilter == filter,
                        onClick = { selectedFilter = filter }
                    )
                }
            }

            Spacer(Modifier.height(H18Spacing.sm))

            // Required state: Missing H18 PC Runtime
            if (!pcRuntimeStatus.installed) {
                H18Card(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = H18Colors.Error
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(H18Spacing.sm)
                    ) {
                        Icon(
                            Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = H18Colors.Error,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(Modifier.weight(1f)) {
                            Text("Thiếu H18 PC Runtime", style = MaterialTheme.typography.titleMedium, color = H18Colors.Error)
                            Text(
                                "Cần cài H18 PC Runtime (com.h18.pcrt) cùng chữ ký để chạy game Unity.",
                                style = MaterialTheme.typography.bodySmall,
                                color = H18Colors.TextSecondary
                            )
                        }
                        TextButton(onClick = onOpenUpdater) {
                            Text("Tải", color = H18Colors.AccentLight)
                        }
                    }
                }
                Spacer(Modifier.height(H18Spacing.sm))
            }

            // Storage permission banner
            if (!hasAllFilesAccess) {
                H18Card(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = H18Colors.Primary
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(H18Spacing.sm)
                    ) {
                        Icon(
                            Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = H18Colors.AccentLight,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(Modifier.weight(1f)) {
                            Text("Cần quyền tất cả tệp", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Giúp đọc thẳng thư mục game dung lượng lớn.",
                                style = MaterialTheme.typography.bodySmall,
                                color = H18Colors.TextSecondary
                            )
                        }
                        Button(
                            onClick = onRequestStorageAccess,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = H18Colors.Primary,
                                contentColor = H18Colors.OnPrimary
                            ),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = H18Spacing.sm, vertical = H18Spacing.xxs)
                        ) {
                            Text("Cấp quyền")
                        }
                    }
                }
                Spacer(Modifier.height(H18Spacing.sm))
            }

            // Required state: Extracting / Archive import progress or error
            if (importProgress.active || importProgress.error != null || importProgress.completedGameTitle != null) {
                ImportStatusCard(
                    progress = importProgress,
                    onCancel = onCancelImport,
                    onDismiss = onDismissImportResult
                )
                Spacer(Modifier.height(H18Spacing.sm))
            }

            // Main content: Empty state or 2-column grid
            if (filteredGames.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(bottom = 72.dp),
                    contentAlignment = Alignment.Center
                ) {
                    H18Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = H18Spacing.md),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(H18Spacing.xs)
                        ) {
                            Icon(
                                Icons.Rounded.VideogameAsset,
                                contentDescription = null,
                                tint = H18Colors.AccentLight,
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = when {
                                    games.isEmpty() -> "Thư viện trống"
                                    selectedFilter == LibraryFilter.RENPY -> "Chưa có game Ren'Py"
                                    else -> "Không tìm thấy game"
                                },
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = when {
                                    games.isEmpty() -> "Thêm game Unity từ file nén (.zip / .7z / .rar) hoặc thư mục."
                                    selectedFilter == LibraryFilter.RENPY -> "Runtime Ren'Py native ARM64 sẽ được bổ sung ở giai đoạn sau."
                                    else -> "Thử đổi từ khóa tìm kiếm hoặc bộ lọc."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = H18Colors.TextSecondary
                            )
                            Spacer(Modifier.height(H18Spacing.xs))
                            if (games.isEmpty()) {
                                Button(
                                    onClick = { showAddSheet = true },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = H18Colors.Primary,
                                        contentColor = H18Colors.OnPrimary
                                    ),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(H18Spacing.xxs))
                                    Text("Thêm game")
                                }
                            } else if (selectedFilter != LibraryFilter.ALL || searchQuery.isNotBlank()) {
                                OutlinedButton(
                                    onClick = {
                                        selectedFilter = LibraryFilter.ALL
                                        searchQuery = ""
                                    },
                                    border = BorderStroke(1.dp, H18Colors.Border),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("Xóa bộ lọc", color = H18Colors.AccentLight)
                                }
                            }
                        }
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    verticalArrangement = Arrangement.spacedBy(H18Spacing.sm),
                    horizontalArrangement = Arrangement.spacedBy(H18Spacing.sm),
                    contentPadding = PaddingValues(bottom = 96.dp)
                ) {
                    items(filteredGames, key = { it.id }) { game ->
                        GameGridCard(
                            game = game,
                            config = configs[game.id],
                            onOpenDetail = { onOpenConfig(game) },
                            onQuickPlay = { onPlayGame(game) }
                        )
                    }
                }
            }
        }
    }

    if (showAddSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAddSheet = false },
            containerColor = H18Colors.Surface,
            scrimColor = H18Colors.Scrim,
            shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = H18Spacing.md)
                    .padding(bottom = H18Spacing.xl),
                verticalArrangement = Arrangement.spacedBy(H18Spacing.sm)
            ) {
                Text("Thêm game", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Chọn nguồn game đã sở hữu trên bộ nhớ máy.",
                    style = MaterialTheme.typography.bodySmall,
                    color = H18Colors.TextSecondary
                )
                Spacer(Modifier.height(H18Spacing.xxs))
                H18Card(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = H18Colors.Primary,
                    onClick = {
                        showAddSheet = false
                        onAddFromArchive()
                    }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(H18Spacing.sm)
                    ) {
                        Icon(
                            Icons.Rounded.Archive,
                            contentDescription = null,
                            tint = H18Colors.AccentLight,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(Modifier.weight(1f)) {
                            Text("Từ file nén", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Giải nén .zip, .7z hoặc .rar (tự nhận diện engine).",
                                style = MaterialTheme.typography.bodySmall,
                                color = H18Colors.TextSecondary
                            )
                        }
                    }
                }
                H18Card(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        showAddSheet = false
                        onAddFromFolder()
                    }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(H18Spacing.sm)
                    ) {
                        Icon(
                            Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            tint = H18Colors.AccentLight,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(Modifier.weight(1f)) {
                            Text("Từ thư mục", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Chọn thư mục game đã giải nén sẵn trên máy.",
                                style = MaterialTheme.typography.bodySmall,
                                color = H18Colors.TextSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ImportStatusCard(
    progress: ImportProgress,
    onCancel: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val isError = progress.error != null
    H18Card(
        modifier = Modifier.fillMaxWidth(),
        borderColor = if (isError) H18Colors.Error else H18Colors.Primary
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = when {
                    progress.active -> progress.stage.ifEmpty { "Đang giải nén..." }
                    isError -> "Lỗi nhập game"
                    else -> "Đã thêm: ${progress.completedGameTitle}"
                },
                style = MaterialTheme.typography.titleMedium,
                color = when {
                    isError -> H18Colors.Error
                    progress.completedGameTitle != null -> H18Colors.AccentLight
                    else -> H18Colors.TextPrimary
                },
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (progress.active) {
                TextButton(onClick = onCancel) { Text("Hủy", color = H18Colors.AccentLight) }
            } else {
                TextButton(onClick = onDismiss) { Text("Đóng", color = H18Colors.AccentLight) }
            }
        }
        if (progress.active) {
            Spacer(Modifier.height(H18Spacing.xs))
            LinearProgressIndicator(
                color = H18Colors.Primary,
                trackColor = H18Colors.Border,
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp))
            )
            Spacer(Modifier.height(H18Spacing.xs))
            val mb = progress.bytesExtracted / (1024 * 1024)
            Text(
                text = "${progress.entriesExtracted} mục · $mb MB · ${progress.currentEntry}",
                style = MaterialTheme.typography.labelSmall,
                color = H18Colors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        } else if (progress.error != null) {
            Text(
                text = progress.error,
                style = MaterialTheme.typography.bodySmall,
                color = H18Colors.TextSecondary
            )
        }
        if (!progress.targetDirPath.isNullOrBlank()) {
            Spacer(Modifier.height(H18Spacing.xxs))
            Text(
                text = "Path: ${progress.targetDirPath}",
                style = MaterialTheme.typography.labelSmall,
                color = H18Colors.TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!progress.active && !isError) {
                Spacer(Modifier.height(H18Spacing.xs))
                OutlinedButton(
                    onClick = {
                        StorageFolderOpener.openFolder(context, progress.targetDirPath)
                            .onSuccess { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() }
                            .onFailure { err -> Toast.makeText(context, "Không mở được thư mục: ${err.message}", Toast.LENGTH_LONG).show() }
                    },
                    border = BorderStroke(1.dp, H18Colors.Border),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Rounded.FolderOpen, null, tint = H18Colors.AccentLight, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(H18Spacing.xxs))
                    Text("Mở thư mục giải nén", color = H18Colors.AccentLight)
                }
            }
        }
    }
}

@Composable
private fun GameGridCard(
    game: GameEntity,
    config: GameConfigEntity?,
    onOpenDetail: () -> Unit,
    onQuickPlay: () -> Unit
) {
    val isRenpy = game.engine.startsWith("RENPY")
    val engineLabel = if (isRenpy) "SẮP CÓ" else engineDisplayLabel(game.engine)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isRenpy) 0.58f else 1f)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onOpenDetail),
        shape = RoundedCornerShape(12.dp),
        color = H18Colors.Surface,
        border = BorderStroke(1.dp, H18Colors.Border),
        tonalElevation = 0.dp
    ) {
        Column {
            H18CoverArt(
                engine = game.engine,
                iconPath = game.iconPath,
                dimmed = isRenpy,
                badgeOverride = if (isRenpy) "SẮP CÓ" else null
            )
            HorizontalDivider(thickness = 1.dp, color = H18Colors.Border)
            Column(
                modifier = Modifier.padding(H18Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(H18Spacing.xxs)
            ) {
                Text(
                    text = game.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isRenpy) H18Colors.TextSecondary else H18Colors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = if (isRenpy) {
                                "${engineDisplayLabel(game.engine)} · Sắp có"
                            } else {
                                engineLabel
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isRenpy) H18Colors.TextSecondary else H18Colors.AccentLight,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = formatLastPlayed(game.lastPlayedAt),
                            style = MaterialTheme.typography.bodySmall,
                            color = H18Colors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (!isRenpy) {
                        Surface(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onQuickPlay),
                            shape = RoundedCornerShape(8.dp),
                            color = H18Colors.Primary,
                            tonalElevation = 0.dp
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Rounded.PlayArrow,
                                    contentDescription = "Chơi ${game.title}",
                                    tint = H18Colors.OnPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
                if (!isRenpy && config != null) {
                    Text(
                        text = "${config.resolution} · ${config.graphicsDriver.uppercase()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = H18Colors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
