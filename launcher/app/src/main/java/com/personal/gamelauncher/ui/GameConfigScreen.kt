package com.personal.gamelauncher.ui

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.personal.gamelauncher.bridge.StorageFolderOpener
import com.personal.gamelauncher.data.GameConfigEntity
import com.personal.gamelauncher.data.GameEntity
import com.personal.gamelauncher.data.SaveBackupInfo
import com.personal.gamelauncher.updater.GameProfileSync
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GameConfigScreen(
    game: GameEntity,
    initialConfig: GameConfigEntity,
    backups: List<SaveBackupInfo>,
    statusMessage: String?,
    onBack: () -> Unit,
    onPlay: (GameEntity) -> Unit,
    onOpenLogs: (String) -> Unit,
    onDeleteGame: (GameEntity, Boolean) -> Unit,
    onSave: (GameEntity, GameConfigEntity) -> Unit,
    onBackupSave: (GameEntity) -> Unit,
    onRestoreSave: (GameEntity, SaveBackupInfo) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var title by remember(game.id) { mutableStateOf(game.title) }
    var exePath by remember(game.id) { mutableStateOf(game.executablePath ?: "") }
    var company by remember(game.id) { mutableStateOf(game.unityCompany ?: "") }
    var product by remember(game.id) { mutableStateOf(game.unityProduct ?: "") }
    var customSavePaths by remember(game.id) { mutableStateOf(game.customSavePaths) }

    var resolution by remember(game.id) { mutableStateOf(initialConfig.resolution) }
    var driver by remember(game.id) { mutableStateOf(initialConfig.graphicsDriver) }
    var dxWrapper by remember(game.id) { mutableStateOf(initialConfig.dxWrapper) }
    var dxvkVersion by remember(game.id) { mutableStateOf(initialConfig.dxvkVersion) }
    var box64Preset by remember(game.id) { mutableStateOf(initialConfig.box64Preset) }
    var customBox64Json by remember(game.id) { mutableStateOf(initialConfig.box64CustomEnvJson ?: "") }
    var execArgs by remember(game.id) { mutableStateOf(initialConfig.execArgs) }
    var forceFullscreen by remember(game.id) { mutableStateOf(initialConfig.forceFullscreen) }
    var extraEnvJson by remember(game.id) { mutableStateOf(initialConfig.extraEnvVarsJson ?: "") }
    var fpsLimit by remember(game.id) { mutableIntStateOf(initialConfig.fpsLimit) }
    var hudMode by remember(game.id) { mutableIntStateOf(initialConfig.hudMode) }
    var profileNote by remember(game.id) { mutableStateOf<String?>(null) }
    var syncingProfile by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    val forceGfxDirect = execArgs.contains("-force-gfx-direct")
    val isRenpy = game.engine.startsWith("RENPY")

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
                        navigationIconContentColor = H18Colors.TextPrimary,
                        actionIconContentColor = H18Colors.TextPrimary
                    ),
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Quay lại")
                        }
                    },
                    title = {
                        Text(
                            text = "Chi tiết game",
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    actions = {
                        TextButton(
                            onClick = {
                                onSave(
                                    game.copy(
                                        title = title.trim().ifEmpty { game.title },
                                        executablePath = exePath.trim().ifEmpty { game.executablePath },
                                        unityCompany = company.trim().ifEmpty { null },
                                        unityProduct = product.trim().ifEmpty { null },
                                        customSavePaths = customSavePaths.trim()
                                    ),
                                    initialConfig.copy(
                                        resolution = resolution,
                                        graphicsDriver = driver,
                                        dxWrapper = dxWrapper,
                                        dxvkVersion = dxvkVersion,
                                        box64Preset = box64Preset,
                                        box64CustomEnvJson = customBox64Json.trim().ifEmpty { null },
                                        execArgs = execArgs.trim(),
                                        forceFullscreen = forceFullscreen,
                                        extraEnvVarsJson = extraEnvJson.trim().ifEmpty { null },
                                        fpsLimit = fpsLimit,
                                        hudMode = hudMode
                                    )
                                )
                            }
                        ) {
                            Icon(Icons.Rounded.Save, null, tint = H18Colors.AccentLight, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(H18Spacing.xxs))
                            Text("Lưu", color = H18Colors.AccentLight)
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
                .verticalScroll(rememberScrollState())
                .padding(H18Spacing.md),
            verticalArrangement = Arrangement.spacedBy(H18Spacing.sm)
        ) {
            // Cover + Title + Primary Play CTA
            Surface(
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
                        badgeOverride = if (isRenpy) "SẮP CÓ" else null,
                        modifier = Modifier.clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                    )
                    HorizontalDivider(thickness = 1.dp, color = H18Colors.Border)
                    Column(
                        modifier = Modifier.padding(H18Spacing.md),
                        verticalArrangement = Arrangement.spacedBy(H18Spacing.xs)
                    ) {
                        Text(game.title, style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "${engineDisplayLabel(game.engine)} · Chơi gần nhất: ${formatLastPlayed(game.lastPlayedAt)}",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = H18Colors.AccentLight
                        )
                        Spacer(Modifier.height(H18Spacing.xxs))
                        Button(
                            onClick = { onPlay(game) },
                            enabled = !isRenpy,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = H18Colors.Primary,
                                contentColor = H18Colors.OnPrimary,
                                disabledContainerColor = H18Colors.Border,
                                disabledContentColor = H18Colors.TextSecondary
                            ),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(H18Spacing.xs))
                            Text(
                                text = if (isRenpy) "Ren'Py (Sắp có)" else "Chơi",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (isRenpy) H18Colors.TextSecondary else H18Colors.OnPrimary
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(H18Spacing.xs)
                        ) {
                            OutlinedButton(
                                onClick = { onOpenLogs(game.id) },
                                border = BorderStroke(1.dp, H18Colors.Border),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Description, null, tint = H18Colors.AccentLight, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(H18Spacing.xxs))
                                Text("Xem log", color = H18Colors.TextPrimary)
                            }
                            OutlinedButton(
                                onClick = { showDeleteDialog = true },
                                border = BorderStroke(1.dp, H18Colors.Border),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, null, tint = H18Colors.TextSecondary, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(H18Spacing.xxs))
                                Text("Xóa", color = H18Colors.TextSecondary)
                            }
                        }
                    }
                }
            }

            if (!statusMessage.isNullOrEmpty()) {
                val isErr = statusMessage.contains("lỗi", ignoreCase = true)
                H18Card(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = if (isErr) H18Colors.Error else H18Colors.Primary
                ) {
                    Text(
                        text = statusMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isErr) H18Colors.Error else H18Colors.AccentLight
                    )
                }
            }

            // General info
            H18SectionHeader("Thông tin chung")
            H18Card(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Tên hiển thị") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(H18Spacing.xs))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(H18Colors.Background, RoundedCornerShape(8.dp))
                        .border(1.dp, H18Colors.Border, RoundedCornerShape(8.dp))
                        .padding(H18Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(H18Spacing.xxs)
                ) {
                    Text(
                        text = "Thư mục game (Path)",
                        style = MaterialTheme.typography.bodySmall,
                        color = H18Colors.AccentLight
                    )
                    Text(
                        text = game.rootDir,
                        style = MaterialTheme.typography.labelSmall,
                        color = H18Colors.TextPrimary
                    )
                }
                Spacer(Modifier.height(H18Spacing.xs))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(H18Spacing.xs)
                ) {
                    OutlinedButton(
                        onClick = {
                            StorageFolderOpener.openFolder(context, game.rootDir)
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
                            StorageFolderOpener.copyPathToClipboard(context, game.rootDir)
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
                Spacer(Modifier.height(H18Spacing.xs))
                OutlinedTextField(
                    value = exePath,
                    onValueChange = { exePath = it },
                    label = { Text("File thực thi (.exe)") },
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Graphics & Box64
            H18SectionHeader("Đồ họa & Hiệu năng")
            H18Card(modifier = Modifier.fillMaxWidth()) {
                Text("Độ phân giải", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(H18Spacing.xs))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(H18Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(H18Spacing.xs)
                ) {
                    listOf("960x540", "1280x720", "1600x900", "1920x1080").forEach { res ->
                        H18FilterPill(res, resolution == res, onClick = { resolution = res })
                    }
                }

                Spacer(Modifier.height(H18Spacing.md))
                Text("Driver đồ họa (Adreno 735)", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(H18Spacing.xs))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(H18Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(H18Spacing.xs)
                ) {
                    H18FilterPill("Turnip 26.2", driver == "turnip", onClick = { driver = "turnip" })
                    H18FilterPill("Vortek 3.0", driver == "vortek", onClick = { driver = "vortek" })
                }

                Spacer(Modifier.height(H18Spacing.md))
                Text("DX Wrapper & DXVK", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(H18Spacing.xs))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(H18Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(H18Spacing.xs)
                ) {
                    H18FilterPill("DXVK", dxWrapper == "dxvk", onClick = { dxWrapper = "dxvk" })
                    H18FilterPill("VKD3D (DX12)", dxWrapper == "vkd3d", onClick = { dxWrapper = "vkd3d" })
                    H18FilterPill("WineD3D", dxWrapper == "wined3d", onClick = { dxWrapper = "wined3d" })
                }
                if (dxWrapper != "wined3d") {
                    Spacer(Modifier.height(H18Spacing.xs))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(H18Spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(H18Spacing.xs)
                    ) {
                        H18FilterPill("DXVK 2.4.1", dxvkVersion == "2.4.1", onClick = { dxvkVersion = "2.4.1" })
                        H18FilterPill("DXVK 1.10.3", dxvkVersion == "1.10.3", onClick = { dxvkVersion = "1.10.3" })
                    }
                }

                Spacer(Modifier.height(H18Spacing.md))
                Text("Preset Box64", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(H18Spacing.xs))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(H18Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(H18Spacing.xs)
                ) {
                    listOf(
                        "UNITY_MONO" to "Unity Mono",
                        "UNITY_IL2CPP" to "Unity IL2CPP",
                        "STABILITY" to "Stability",
                        "PERFORMANCE" to "Performance",
                        "CUSTOM" to "Custom"
                    ).forEach { (id, label) ->
                        H18FilterPill(label, box64Preset == id, onClick = { box64Preset = id })
                    }
                }

                if (box64Preset == "CUSTOM") {
                    Spacer(Modifier.height(H18Spacing.xs))
                    OutlinedTextField(
                        value = customBox64Json,
                        onValueChange = { customBox64Json = it },
                        label = { Text("Box64 JSON tùy chỉnh") },
                        placeholder = { Text("{\"BOX64_DYNAREC_STRONGMEM\":\"1\"}") },
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(Modifier.height(H18Spacing.md))
                Text("Giới hạn FPS", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(H18Spacing.xs))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(H18Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(H18Spacing.xs)
                ) {
                    listOf(0 to "Tắt", 30 to "30", 45 to "45", 60 to "60", 90 to "90", 120 to "120").forEach { (fps, label) ->
                        H18FilterPill(label, fpsLimit == fps, onClick = { fpsLimit = fps })
                    }
                }

                Spacer(Modifier.height(H18Spacing.md))
                Text("Hiển thị FPS HUD", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(H18Spacing.xs))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(H18Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(H18Spacing.xs)
                ) {
                    listOf(0 to "Tắt", 1 to "Chỉ FPS", 2 to "Đầy đủ").forEach { (mode, label) ->
                        H18FilterPill(label, hudMode == mode, onClick = { hudMode = mode })
                    }
                }

                Spacer(Modifier.height(H18Spacing.md))
                OutlinedButton(
                    enabled = !syncingProfile,
                    onClick = {
                        syncingProfile = true
                        profileNote = "Đang tải hồ sơ cấu hình từ GitHub Pages..."
                        scope.launch {
                            val catalog = GameProfileSync.syncFromGitHub(context).getOrNull()
                                ?: GameProfileSync.loadCached(context)
                            syncingProfile = false
                            if (catalog == null || catalog.profiles.isEmpty()) {
                                profileNote = "Không tải được game-profiles.json."
                            } else {
                                val matched = GameProfileSync.findBestProfile(game, catalog.profiles)
                                if (matched != null) {
                                    resolution = matched.resolution
                                    driver = matched.graphicsDriver
                                    dxWrapper = matched.dxWrapper
                                    dxvkVersion = matched.dxvkVersion
                                    box64Preset = matched.box64Preset
                                    execArgs = matched.execArgs
                                    forceFullscreen = matched.forceFullscreen
                                    fpsLimit = matched.fpsLimit
                                    hudMode = matched.hudMode
                                    extraEnvJson = matched.extraEnvVarsJson
                                    profileNote = "Đã áp dụng '${matched.name}'. ${matched.notes} Bấm Lưu để ghi lại."
                                } else {
                                    profileNote = "Không tìm thấy hồ sơ phù hợp."
                                }
                            }
                        }
                    },
                    border = BorderStroke(1.dp, H18Colors.Primary),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.AutoFixHigh, null, tint = H18Colors.AccentLight, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(H18Spacing.xs))
                    Text(
                        if (syncingProfile) "Đang đồng bộ..." else "Áp dụng cấu hình tối ưu (GitHub Profiles)",
                        color = H18Colors.AccentLight
                    )
                }
                if (!profileNote.isNullOrBlank()) {
                    Spacer(Modifier.height(H18Spacing.xxs))
                    Text(
                        text = profileNote.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = H18Colors.AccentLight
                    )
                }

                Spacer(Modifier.height(H18Spacing.md))
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text("Thêm cờ -force-gfx-direct", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Khắc phục màn hình đen trên nhiều game Unity.",
                            style = MaterialTheme.typography.bodySmall,
                            color = H18Colors.TextSecondary
                        )
                    }
                    Switch(
                        checked = forceGfxDirect,
                        colors = switchColors,
                        onCheckedChange = { checked ->
                            execArgs = if (checked) {
                                if (execArgs.contains("-force-gfx-direct")) execArgs else "$execArgs -force-gfx-direct".trim()
                            } else {
                                execArgs.replace("-force-gfx-direct", "").replace(Regex("\\s+"), " ").trim()
                            }
                        }
                    )
                }

                Spacer(Modifier.height(H18Spacing.xs))
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("Ép toàn màn hình", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Switch(checked = forceFullscreen, colors = switchColors, onCheckedChange = { forceFullscreen = it })
                }

                Spacer(Modifier.height(H18Spacing.xs))
                OutlinedTextField(
                    value = execArgs,
                    onValueChange = { execArgs = it },
                    label = { Text("Đối số khởi chạy (execArgs)") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(H18Spacing.xs))
                OutlinedTextField(
                    value = extraEnvJson,
                    onValueChange = { extraEnvJson = it },
                    label = { Text("Biến môi trường bổ sung (JSON)") },
                    placeholder = { Text("{\"TU_DEBUG\":\"noconform\"}") },
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Read-only Controls note
            H18SectionHeader("Điều khiển")
            H18Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(H18Spacing.sm)
                ) {
                    Icon(
                        Icons.Rounded.SportsEsports,
                        contentDescription = null,
                        tint = H18Colors.AccentLight,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(H18Spacing.xxs)) {
                        Text(
                            text = if (initialConfig.controlProfileId.isNullOrBlank()) {
                                "Hồ sơ điều khiển: Mặc định (H18 PC Runtime)"
                            } else {
                                "Hồ sơ điều khiển: ${initialConfig.controlProfileId}"
                            },
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Cảm ứng (Touchpad / Chạm trực tiếp / 3D Raw), nút ảo và tay cầm được chỉnh trực tiếp trong overlay của H18 PC Runtime khi game đang chạy.",
                            style = MaterialTheme.typography.bodySmall,
                            color = H18Colors.TextSecondary
                        )
                    }
                }
            }

            // Save backup & restore
            H18SectionHeader("Save & Registry PlayerPrefs")
            H18Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(H18Spacing.xs),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = company,
                        onValueChange = { company = it },
                        label = { Text("Company") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = product,
                        onValueChange = { product = it },
                        label = { Text("Product") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(H18Spacing.xs))
                OutlinedTextField(
                    value = customSavePaths,
                    onValueChange = { customSavePaths = it },
                    label = { Text("Đường dẫn save bổ sung (ngăn cách bằng ;)") },
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(H18Spacing.sm))
                Button(
                    onClick = { onBackupSave(game) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = H18Colors.Primary,
                        contentColor = H18Colors.OnPrimary
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Backup, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(H18Spacing.xs))
                    Text("Sao lưu save ngay (.zip)")
                }

                if (backups.isNotEmpty()) {
                    Spacer(Modifier.height(H18Spacing.sm))
                    val fmt = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()) }
                    backups.forEach { info ->
                        HorizontalDivider(thickness = 1.dp, color = H18Colors.Border)
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = H18Spacing.xs),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(info.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${fmt.format(Date(info.lastModified))} · ${info.sizeBytes / 1024} KB",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = H18Colors.TextSecondary
                                )
                            }
                            OutlinedButton(
                                onClick = { onRestoreSave(game, info) },
                                border = BorderStroke(1.dp, H18Colors.Border),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(Icons.Rounded.Restore, null, tint = H18Colors.AccentLight, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(H18Spacing.xxs))
                                Text("Khôi phục", color = H18Colors.AccentLight)
                            }
                        }
                    }
                } else {
                    Spacer(Modifier.height(H18Spacing.xs))
                    Text(
                        "Chưa có bản sao lưu nào cho game này.",
                        style = MaterialTheme.typography.bodySmall,
                        color = H18Colors.TextSecondary
                    )
                }
            }
            Spacer(Modifier.height(H18Spacing.lg))
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            containerColor = H18Colors.Surface,
            titleContentColor = H18Colors.TextPrimary,
            textContentColor = H18Colors.TextSecondary,
            title = { Text("Xóa game khỏi thư viện?") },
            text = { Text("Chỉ gỡ \"${game.title}\" khỏi danh sách hay xóa luôn cả thư mục game trên máy?") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteDialog = false
                    onDeleteGame(game, false)
                    onBack()
                }) { Text("Chỉ gỡ", color = H18Colors.AccentLight) }
            },
            dismissButton = {
                TextButton(onClick = {
                    showDeleteDialog = false
                    onDeleteGame(game, true)
                    onBack()
                }) { Text("Xóa cả file", color = H18Colors.Error) }
            }
        )
    }
}
