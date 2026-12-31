package com.personal.gamelauncher.ui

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Restore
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.personal.gamelauncher.data.GameConfigEntity
import com.personal.gamelauncher.data.GameEntity
import com.personal.gamelauncher.data.SaveBackupInfo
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
    onSave: (GameEntity, GameConfigEntity) -> Unit,
    onBackupSave: (GameEntity) -> Unit,
    onRestoreSave: (GameEntity, SaveBackupInfo) -> Unit
) {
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

    val forceGfxDirect = execArgs.contains("-force-gfx-direct")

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
                title = { Text("Cấu hình game", fontWeight = FontWeight.Bold) },
                actions = {
                    Button(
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
                                    extraEnvVarsJson = extraEnvJson.trim().ifEmpty { null }
                                )
                            )
                        },
                        modifier = Modifier.padding(end = 12.dp)
                    ) { Text("Lưu") }
                }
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
            if (!statusMessage.isNullOrEmpty()) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Text(
                        statusMessage,
                        modifier = Modifier.padding(12.dp),
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Tên hiển thị") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            OutlinedTextField(
                value = exePath,
                onValueChange = { exePath = it },
                label = { Text("File thực thi (.exe)") },
                modifier = Modifier.fillMaxWidth()
            )

            SectionTitle("Độ phân giải")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("960x540", "1280x720", "1600x900", "1920x1080").forEach { res ->
                    FilterChip(
                        selected = resolution == res,
                        onClick = { resolution = res },
                        label = { Text(res) }
                    )
                }
            }

            SectionTitle("Driver đồ họa (Adreno 735)")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = driver == "turnip", onClick = { driver = "turnip" }, label = { Text("Turnip 26.2 (Chính)") })
                FilterChip(selected = driver == "vortek", onClick = { driver = "vortek" }, label = { Text("Vortek 3.0 (Dự phòng)") })
            }

            SectionTitle("DX Wrapper & DXVK")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = dxWrapper == "dxvk", onClick = { dxWrapper = "dxvk" }, label = { Text("DXVK") })
                FilterChip(selected = dxWrapper == "vkd3d", onClick = { dxWrapper = "vkd3d" }, label = { Text("VKD3D (DX12)") })
                FilterChip(selected = dxWrapper == "wined3d", onClick = { dxWrapper = "wined3d" }, label = { Text("WineD3D") })
            }
            if (dxWrapper != "wined3d") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = dxvkVersion == "2.4.1", onClick = { dxvkVersion = "2.4.1" }, label = { Text("DXVK 2.4.1 (Mới)") })
                    FilterChip(selected = dxvkVersion == "1.10.3", onClick = { dxvkVersion = "1.10.3" }, label = { Text("DXVK 1.10.3 (Ổn định)") })
                }
            }

            SectionTitle("Preset Box64")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "UNITY_MONO" to "Unity Mono",
                    "UNITY_IL2CPP" to "Unity IL2CPP",
                    "STABILITY" to "Stability",
                    "PERFORMANCE" to "Performance",
                    "CUSTOM" to "Custom"
                ).forEach { (id, label) ->
                    FilterChip(
                        selected = box64Preset == id,
                        onClick = { box64Preset = id },
                        label = { Text(label) }
                    )
                }
            }

            if (box64Preset == "CUSTOM") {
                OutlinedTextField(
                    value = customBox64Json,
                    onValueChange = { customBox64Json = it },
                    label = { Text("Box64 JSON tùy chỉnh") },
                    placeholder = { Text("{\"BOX64_DYNAREC_STRONGMEM\":\"1\"}") },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text("Thêm cờ -force-gfx-direct", fontWeight = FontWeight.Medium)
                    Text(
                        "Khắc phục màn hình đen trên nhiều game Unity",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = forceGfxDirect,
                    onCheckedChange = { checked ->
                        execArgs = if (checked) {
                            if (execArgs.contains("-force-gfx-direct")) execArgs else "$execArgs -force-gfx-direct".trim()
                        } else {
                            execArgs.replace("-force-gfx-direct", "").replace(Regex("\\s+"), " ").trim()
                        }
                    }
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Ép toàn màn hình (Force Fullscreen)", modifier = Modifier.weight(1f))
                Switch(checked = forceFullscreen, onCheckedChange = { forceFullscreen = it })
            }

            OutlinedTextField(
                value = execArgs,
                onValueChange = { execArgs = it },
                label = { Text("Đối số khởi chạy (execArgs)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            OutlinedTextField(
                value = extraEnvJson,
                onValueChange = { extraEnvJson = it },
                label = { Text("Biến môi trường bổ sung (JSON)") },
                placeholder = { Text("{\"TU_DEBUG\":\"noconform\"}") },
                modifier = Modifier.fillMaxWidth()
            )

            SectionTitle("Sao lưu & Khôi phục Save (kèm Registry PlayerPrefs)")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = company,
                    onValueChange = { company = it },
                    label = { Text("Company (Unity)") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                OutlinedTextField(
                    value = product,
                    onValueChange = { product = it },
                    label = { Text("Product (Unity)") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
            }
            OutlinedTextField(
                value = customSavePaths,
                onValueChange = { customSavePaths = it },
                label = { Text("Đường dẫn save bổ sung (ngăn cách bởi dấu ;)") },
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = { onBackupSave(game) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Backup, null)
                Spacer(Modifier.width(8.dp))
                Text("Sao lưu save ngay (.zip)")
            }

            if (backups.isNotEmpty()) {
                val fmt = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()) }
                backups.forEach { info ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(info.name, fontWeight = FontWeight.Medium)
                                Text(
                                    "${fmt.format(Date(info.lastModified))} · ${info.sizeBytes / 1024} KB",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            OutlinedButton(onClick = { onRestoreSave(game, info) }) {
                                Icon(Icons.Default.Restore, null)
                                Spacer(Modifier.width(4.dp))
                                Text("Khôi phục")
                            }
                        }
                    }
                }
            } else {
                Text(
                    "Chưa có bản sao lưu nào cho game này.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary
    )
}
