package com.personal.gamelauncher.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.personal.gamelauncher.security.AppLockVerifier
import com.personal.gamelauncher.security.IntegrityReport
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun TamperBlockedScreen(
    report: IntegrityReport,
    onExit: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Security,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        text = "Phát hiện vi phạm toàn vẹn",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Mã trạng thái: 0x${report.flags.toString(16).uppercase()}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    report.details.forEach { detail ->
                        Text(
                            text = "• $detail",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = onExit,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Thoát ứng dụng")
                    }
                }
            }
        }
    }
}

@Composable
fun AppLockScreen(
    initialFailedAttempts: Int,
    initialLockoutUntilMs: Long,
    onVerify: suspend (CharArray) -> Boolean,
    onFailedAttempt: (attempts: Int, lockoutUntilMs: Long) -> Unit,
    onUnlocked: () -> Unit,
    onExit: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    var verifying by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var failedAttempts by remember { mutableStateOf(initialFailedAttempts) }
    var lockoutUntilMs by remember { mutableLongStateOf(initialLockoutUntilMs) }
    var remainingSec by remember { mutableLongStateOf(0L) }

    LaunchedEffect(lockoutUntilMs) {
        while (true) {
            val remMs = AppLockVerifier.remainingLockoutMs(lockoutUntilMs, System.currentTimeMillis())
            remainingSec = (remMs + 999L) / 1000L
            if (remMs <= 0L) break
            delay(500L)
        }
    }

    val isLockedOut = remainingSec > 0L

    fun submit() {
        if (verifying || isLockedOut || input.isEmpty()) return
        val chars = input.toCharArray()
        verifying = true
        errorMsg = null
        scope.launch {
            val ok = try {
                onVerify(chars)
            } finally {
                chars.fill('\u0000')
            }
            verifying = false
            if (ok) {
                input = ""
                onUnlocked()
            } else {
                val nextAttempts = failedAttempts + 1
                failedAttempts = nextAttempts
                val delayMs = AppLockVerifier.lockoutDurationMs(nextAttempts)
                val nextUntil = if (delayMs > 0L) System.currentTimeMillis() + delayMs else 0L
                lockoutUntilMs = nextUntil
                input = ""
                onFailedAttempt(nextAttempts, nextUntil)
                errorMsg = if (delayMs > 0L) {
                    "Sai quá nhiều lần. Tạm khóa ${delayMs / 1000L}s."
                } else {
                    "Sai khóa/mật khẩu (lần $nextAttempts/${AppLockVerifier.FREE_ATTEMPTS})."
                }
            }
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        text = "Game Launcher đã khóa",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Nhập khóa bí mật để mở thư viện game và công cụ quản lý.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    OutlinedTextField(
                        value = input,
                        onValueChange = {
                            input = it
                            errorMsg = null
                        },
                        label = { Text("Khóa / Mật khẩu") },
                        singleLine = true,
                        enabled = !verifying && !isLockedOut,
                        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { submit() }),
                        trailingIcon = {
                            IconButton(onClick = { visible = !visible }) {
                                Icon(
                                    imageVector = if (visible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (visible) "Ẩn" else "Hiện"
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (isLockedOut) {
                        Text(
                            text = "Tạm khóa do nhập sai nhiều lần. Thử lại sau ${remainingSec}s.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else if (errorMsg != null) {
                        Text(
                            text = errorMsg ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    Button(
                        onClick = { submit() },
                        enabled = !verifying && !isLockedOut && input.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (verifying) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Text("Mở khóa")
                        }
                    }

                    OutlinedButton(
                        onClick = onExit,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Thoát")
                    }
                }
            }
        }
    }
}
