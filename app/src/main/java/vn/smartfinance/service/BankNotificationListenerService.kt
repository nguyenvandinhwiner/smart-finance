package vn.smartfinance.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import vn.smartfinance.core.logging.AppLogger
import vn.smartfinance.data.bank.BankParserRegistry
import vn.smartfinance.domain.usecase.AutoCategorizeUseCase
import vn.smartfinance.domain.usecase.CaptureTransactionUseCase
import javax.inject.Inject

/**
 * Bắt thông báo biến động số dư (app ngân hàng/ví hoặc SMS) → Registry → CaptureTransactionUseCase
 * (DedupChecker ±5 phút, PENDING_NOTE nếu lời nhắn chung chung).
 * Không lưu, không log nội dung thông báo; mọi lỗi bị chặn tại đây để service không chết.
 */
@AndroidEntryPoint
class BankNotificationListenerService : NotificationListenerService() {

    @Inject lateinit var registry: BankParserRegistry

    @Inject lateinit var capture: CaptureTransactionUseCase

    @Inject lateinit var autoCategorize: AutoCategorizeUseCase

    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, e -> AppLogger.w(TAG, "capture failed", e) },
    )

    override fun onListenerConnected() {
        runCatching { scope.launch { registry.ensureLoaded() } }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        runCatching { sbn?.let(::handle) }.onFailure { AppLogger.w(TAG, "skip notification", it) }
    }

    private fun handle(sbn: StatusBarNotification) {
        val packageName = sbn.packageName ?: return
        if (packageName == this.packageName) return
        val notification = sbn.notification ?: return
        if (notification.flags and IGNORED_FLAGS != 0) return
        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))
            ?.toString().orEmpty()
        if (text.isBlank()) return
        val postedAt = sbn.postTime
        scope.launch {
            registry.ensureLoaded()
            if (!registry.watches(packageName)) return@launch
            val parser = registry.find(packageName, title, text) ?: return@launch
            parser.parse(title, text, postedAt)?.let { autoCategorize.afterCapture(capture(it), it) }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private companion object {
        const val TAG = "BankListener"
        const val IGNORED_FLAGS = Notification.FLAG_GROUP_SUMMARY or Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE
    }
}
