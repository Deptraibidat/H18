package com.personal.gamelauncher.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.personal.gamelauncher.data.GameConfigEntity

data class CrashReportUi(
    val sessionId: String,
    val gameId: String,
    val gameTitle: String,
    val exitCode: Int,
    val errorSummary: String?,
    val currentConfig: GameConfigEntity
)

/**
 * Shown ONLY after a session exits abnormally (SPEC v1.1 Section 4.5).
 * Never shown proactively before launching games.
 */
@Composable
fun CrashRecoveryDialog(
    report: CrashReportUi,
    onApplyFix: (GameConfigEntity) -> Unit,
    onOpenLogs: () -> Unit,
    onSendLogToPc: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val cfg = report.currentConfig
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Game bị thoát bất thường (mã ${report.exitCode})") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "\"${report.gameTitle}\" đã dừng đột ngột." +
                        (if (!report.errorSummary.isNullOrBlank()) "\n\nChi tiết: ${report.errorSummary}" else ""),
                    style = MaterialTheme.typography.bodySmall
                )
                Text("Gợi ý thử nhanh 1 chạm:", fontWeight = FontWeight.SemiBold)

                val altDxvk = if (cfg.dxvkVersion == "2.4.1") "1.10.3" else "2.4.1"
                OutlinedButton(
                    onClick = { onApplyFix(cfg.copy(dxvkVersion = altDxvk)) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Đổi DXVK sang $altDxvk") }

                if (!cfg.execArgs.contains("-force-gfx-direct")) {
                    OutlinedButton(
                        onClick = {
                            val newArgs = "${cfg.execArgs} -force-gfx-direct".trim()
                            onApplyFix(cfg.copy(execArgs = newArgs))
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Bật cờ -force-gfx-direct") }
                }

                if (cfg.box64Preset != "STABILITY") {
                    OutlinedButton(
                        onClick = { onApplyFix(cfg.copy(box64Preset = "STABILITY")) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Chuyển Box64 sang Stability") }
                }

                val altDriver = if (cfg.graphicsDriver == "turnip") "vortek" else "turnip"
                OutlinedButton(
                    onClick = { onApplyFix(cfg.copy(graphicsDriver = altDriver)) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Đổi driver sang ${altDriver.uppercase()}") }

                Button(
                    onClick = onSendLogToPc,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Gửi log lên PC để kiểm tra") }
            }
        },
        confirmButton = {
            Button(onClick = onOpenLogs) { Text("Xem Log") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Đóng") }
        }
    )
}
