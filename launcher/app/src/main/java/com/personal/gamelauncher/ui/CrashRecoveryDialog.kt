package com.personal.gamelauncher.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
 * Shown ONLY after a session exits abnormally.
 * Uses H18Colors.Error exclusively for the failure accent.
 */
@Composable
fun CrashRecoveryDialog(
    report: CrashReportUi,
    onApplyFix: (GameConfigEntity) -> Unit,
    onOpenLogs: () -> Unit,
    onSendLogToGitHub: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val cfg = report.currentConfig
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = H18Colors.Surface,
        titleContentColor = H18Colors.TextPrimary,
        textContentColor = H18Colors.TextSecondary,
        shape = RoundedCornerShape(16.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(H18Spacing.xs)
            ) {
                Icon(
                    Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = H18Colors.Error,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = "Game thoát lỗi (mã ${report.exitCode})",
                    style = MaterialTheme.typography.titleMedium,
                    color = H18Colors.Error
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(H18Spacing.xs)) {
                Text(
                    text = "\"${report.gameTitle}\" đã dừng đột ngột." +
                        (if (!report.errorSummary.isNullOrBlank()) "\n\n${report.errorSummary}" else ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = H18Colors.TextPrimary
                )
                Text(
                    "Thử nhanh 1 chạm:",
                    style = MaterialTheme.typography.titleSmall,
                    color = H18Colors.AccentLight
                )

                val altDxvk = if (cfg.dxvkVersion == "2.4.1") "1.10.3" else "2.4.1"
                OutlinedButton(
                    onClick = { onApplyFix(cfg.copy(dxvkVersion = altDxvk)) },
                    border = BorderStroke(1.dp, H18Colors.Border),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Đổi DXVK sang $altDxvk", color = H18Colors.TextPrimary) }

                if (!cfg.execArgs.contains("-force-gfx-direct")) {
                    OutlinedButton(
                        onClick = {
                            val newArgs = "${cfg.execArgs} -force-gfx-direct".trim()
                            onApplyFix(cfg.copy(execArgs = newArgs))
                        },
                        border = BorderStroke(1.dp, H18Colors.Border),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Bật cờ -force-gfx-direct", color = H18Colors.TextPrimary) }
                }

                if (cfg.box64Preset != "STABILITY") {
                    OutlinedButton(
                        onClick = { onApplyFix(cfg.copy(box64Preset = "STABILITY")) },
                        border = BorderStroke(1.dp, H18Colors.Border),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Chuyển Box64 sang Stability", color = H18Colors.TextPrimary) }
                }

                val altDriver = if (cfg.graphicsDriver == "turnip") "vortek" else "turnip"
                OutlinedButton(
                    onClick = { onApplyFix(cfg.copy(graphicsDriver = altDriver)) },
                    border = BorderStroke(1.dp, H18Colors.Border),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Đổi driver sang ${altDriver.uppercase()}", color = H18Colors.TextPrimary) }

                Button(
                    onClick = onSendLogToGitHub,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = H18Colors.Primary,
                        contentColor = H18Colors.OnPrimary
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.CloudUpload, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(H18Spacing.xs))
                    Text("Gửi log lên GitHub")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onOpenLogs,
                colors = ButtonDefaults.buttonColors(
                    containerColor = H18Colors.Primary,
                    contentColor = H18Colors.OnPrimary
                ),
                shape = RoundedCornerShape(8.dp)
            ) { Text("Xem Log") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Đóng", color = H18Colors.TextSecondary) }
        }
    )
}
