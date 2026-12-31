package com.personal.gamelauncher.updater

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

class InstallResultReceiver : BroadcastReceiver() {
    companion object {
        private val _statusMessage = MutableStateFlow<String?>(null)
        val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

        private val _pendingConfirmIntent = MutableSharedFlow<Intent>(extraBufferCapacity = 1)
        val pendingConfirmIntent: SharedFlow<Intent> = _pendingConfirmIntent.asSharedFlow()

        fun clearMessage() {
            _statusMessage.value = null
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirmIntent: Intent? = intent.getParcelableExtra(Intent.EXTRA_INTENT)
                if (confirmIntent != null) {
                    confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    // Prefer launching from foreground UpdateScreen to bypass Android 14-17 BAL restrictions.
                    val hasCollector = _pendingConfirmIntent.subscriptionCount.value > 0
                    if (hasCollector && _pendingConfirmIntent.tryEmit(confirmIntent)) {
                        _statusMessage.value = "Đang mở xác nhận cài đặt..."
                    } else {
                        runCatching { context.startActivity(confirmIntent) }
                            .onFailure {
                                _statusMessage.value = "Không tự mở được hộp xác nhận. Hãy bấm nút 'Mở lại trình cài đặt'."
                            }
                    }
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                _statusMessage.value = "Cài đặt bản cập nhật thành công!"
            }
            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                _statusMessage.value = "Đã hủy cài đặt cập nhật."
            }
            else -> {
                _statusMessage.value = "Cài đặt thất bại: ${message ?: "mã lỗi $status"}"
            }
        }
    }
}
