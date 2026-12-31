package com.personal.gamelauncher.security

import android.content.Context
import com.personal.gamelauncher.BuildConfig

data class IntegrityReport(
    val ok: Boolean,
    val flags: Int,
    val details: List<String>
)

/**
 * JNI-backed integrity & App Lock verification guard.
 * Secrets (salt, derived PBKDF2 hash, expected signing cert SHA-256) are stored
 * XOR-obfuscated inside libarchive_jni.so, never as plaintext in DEX or source control.
 */
object NativeSecurityGuard {
    const val FLAG_TRACER_DETECTED = 1 shl 0
    const val FLAG_DEBUGGABLE = 1 shl 1
    const val FLAG_CERT_MISMATCH = 1 shl 2
    const val FLAG_PKG_MISMATCH = 1 shl 3
    const val FLAG_HOOK_DETECTED = 1 shl 4
    private const val FLAG_LIB_MISSING = 1 shl 15

    private val loaded: Boolean = runCatching {
        System.loadLibrary("archive_jni")
        true
    }.getOrDefault(false)

    @JvmStatic
    fun isAppLockEnabled(): Boolean {
        if (!loaded) return BuildConfig.APP_LOCK_ENABLED
        return runCatching { nativeIsLockEnabled() }.getOrDefault(BuildConfig.APP_LOCK_ENABLED)
    }

    fun checkIntegrity(context: Context): IntegrityReport {
        if (!loaded) {
            return IntegrityReport(
                ok = false,
                flags = FLAG_LIB_MISSING,
                details = listOf("Không nạp được thư viện bảo vệ native (libarchive_jni.so).")
            )
        }
        val flags = runCatching { nativeCheckRuntimeIntegrity(context.applicationContext) }
            .getOrDefault(FLAG_LIB_MISSING)
        val reasons = buildList {
            if (flags and FLAG_TRACER_DETECTED != 0) add("Phát hiện trình gỡ lỗi (TracerPid).")
            if (flags and FLAG_DEBUGGABLE != 0) add("Bản build bị bật chế độ debuggable.")
            if (flags and FLAG_CERT_MISMATCH != 0) add("Chữ ký APK không khớp (ứng dụng có thể đã bị chỉnh sửa/ký lại).")
            if (flags and FLAG_PKG_MISMATCH != 0) add("Tên gói ứng dụng (packageName) bị thay đổi.")
            if (flags and FLAG_HOOK_DETECTED != 0) add("Phát hiện công cụ can thiệp bộ nhớ (Frida/Xposed).")
            if (flags and FLAG_LIB_MISSING != 0) add("Lỗi kiểm tra toàn vẹn native.")
        }
        return IntegrityReport(ok = flags == 0, flags = flags, details = reasons)
    }

    fun verifyPassphrase(passphrase: CharArray): Boolean {
        if (!loaded) return false
        if (!nativeIsLockEnabled()) return true
        val saltHex = nativeGetLockSaltHex()
        val iters = nativeGetLockIterations()
        if (saltHex.length < 32 || iters < 10_000) return false
        val derived = AppLockVerifier.deriveHashHex(passphrase, saltHex, iters)
        return nativeVerifyDerivedHash(derived)
    }

    private external fun nativeIsLockEnabled(): Boolean
    private external fun nativeGetLockSaltHex(): String
    private external fun nativeGetLockIterations(): Int
    private external fun nativeCheckRuntimeIntegrity(context: Context): Int
    private external fun nativeVerifyDerivedHash(derivedHashHex: String): Boolean
}
