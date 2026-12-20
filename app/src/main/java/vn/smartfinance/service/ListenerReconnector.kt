package vn.smartfinance.service

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.service.notification.NotificationListenerService
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import vn.smartfinance.core.logging.AppLogger
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Gọi lại trình đọc thông báo khi quyền vẫn "Đã cấp" mà nó không chạy (D110) — hay gặp trên Xiaomi/Oppo/Vivo sau khi
 * hệ thống dọn app. Bước 1: `requestRebind`. Bước 2 (máy lờ bước 1): tắt/bật lại component của trình đọc ⇒ hệ thống
 * buộc phải nối lại, tương đương người dùng tắt/bật quyền. Mỗi bước chờ tối đa [WAIT_MS].
 */
@Singleton
class ListenerReconnector @Inject constructor(
    @ApplicationContext private val context: Context,
    private val diagnostics: CaptureDiagnostics,
) {
    private val component get() = ComponentName(context, BankNotificationListenerService::class.java)

    /** true nếu trình đọc đang chạy (sẵn hoặc sau khi gọi lại). */
    suspend fun ensureRunning(): Boolean {
        if (awaitConnected(0)) return true
        if (awaitConnected(WAIT_MS)) return true // vừa khởi động tiến trình: hệ thống thường tự nối trong vài giây
        runCatching { NotificationListenerService.requestRebind(component) }.onFailure { AppLogger.w(TAG, "rebind failed", it) }
        if (awaitConnected(WAIT_MS)) return true
        runCatching { toggleComponent() }.onFailure { AppLogger.w(TAG, "toggle failed", it) }
        return awaitConnected(WAIT_MS)
    }

    private fun toggleComponent() {
        val pm = context.packageManager
        pm.setComponentEnabledSetting(component, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        pm.setComponentEnabledSetting(component, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
    }

    private suspend fun awaitConnected(timeoutMs: Long): Boolean =
        diagnostics.state.value.listenerConnected ||
            (timeoutMs > 0 && withTimeoutOrNull(timeoutMs) { diagnostics.state.first { it.listenerConnected } } != null)

    private companion object {
        const val TAG = "ListenerReconnector"
        const val WAIT_MS = 8_000L
    }
}
