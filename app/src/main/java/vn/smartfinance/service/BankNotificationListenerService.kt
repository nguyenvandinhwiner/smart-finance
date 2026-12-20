package vn.smartfinance.service

import android.app.Notification
import android.content.ComponentName
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import vn.smartfinance.core.common.getOrNull
import vn.smartfinance.core.logging.AppLogger
import vn.smartfinance.core.session.ActiveSession
import vn.smartfinance.data.bank.BankParserRegistry
import vn.smartfinance.data.bank.BankText
import vn.smartfinance.data.sheets.NotificationOrigin
import vn.smartfinance.data.sheets.SheetSyncRepository
import vn.smartfinance.domain.model.CapturedTransaction
import vn.smartfinance.domain.usecase.AutoCategorizeUseCase
import vn.smartfinance.domain.usecase.CaptureOutcome
import vn.smartfinance.domain.usecase.CaptureTransactionUseCase
import javax.inject.Inject

/**
 * Bắt thông báo biến động số dư (app ngân hàng/ví hoặc SMS) → Registry → CaptureTransactionUseCase
 * (DedupChecker ±5 phút, PENDING_NOTE nếu lời nhắn chung chung) → hàng đợi Google Sheets (D105).
 * Không lưu, không log nội dung thông báo; mọi lỗi bị chặn tại đây để service không chết.
 */
@AndroidEntryPoint
class BankNotificationListenerService : NotificationListenerService() {

    @Inject lateinit var registry: BankParserRegistry

    @Inject lateinit var session: ActiveSession

    @Inject lateinit var capture: CaptureTransactionUseCase

    @Inject lateinit var autoCategorize: AutoCategorizeUseCase

    @Inject lateinit var diagnostics: CaptureDiagnostics

    @Inject lateinit var sheetSync: SheetSyncRepository

    @Inject lateinit var scheduler: CaptureScheduler

    @Inject lateinit var accessMonitor: NotificationAccessMonitor

    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, e -> AppLogger.w(TAG, "capture failed", e) },
    )

    override fun onListenerConnected() {
        runCatching {
            diagnostics.setConnected(true)
            scope.launch { registry.ensureLoaded() }
            scope.launch { accessMonitor.check() } // vừa nối lại ⇒ gỡ cảnh báo mất quyền nếu đang hiện
        }
    }

    /**
     * Hệ thống ngắt kết nối (tiết kiệm pin, cập nhật app, người dùng/hệ thống tắt quyền…) ⇒ xin kết nối lại để không lỡ
     * thông báo, và hẹn WorkManager kiểm tra quyền: bị tắt quyền thì báo + chấm trên icon (D106).
     */
    override fun onListenerDisconnected() {
        runCatching {
            diagnostics.setConnected(false)
            requestRebind(ComponentName(this, BankNotificationListenerService::class.java))
        }.onFailure { AppLogger.w(TAG, "rebind failed", it) }
        runCatching { scheduler.checkAccessSoon() }.onFailure { AppLogger.w(TAG, "access check schedule failed", it) }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        runCatching { sbn?.let(::handle) }.onFailure { AppLogger.w(TAG, "skip notification", it) }
    }

    private fun handle(sbn: StatusBarNotification) {
        if (!session.signedIn) return // chưa đăng nhập ⇒ không ghi vào tài khoản nào (D99)
        val packageName = sbn.packageName ?: return
        if (packageName == this.packageName || !registry.mayWatch(packageName)) return
        val notification = sbn.notification ?: return
        if (notification.flags and IGNORED_FLAGS != 0) return
        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val segments = NotificationSegments.from(extras)
        if (segments.isEmpty()) return
        val postedAt = BankText.eventTime(notification.`when`, sbn.postTime)
        scope.launch {
            registry.ensureLoaded()
            var recognized = false
            // Mỗi tin một giao dịch: thông báo gộp 2 biến động không còn bị mất tin (D104).
            for (segment in segments) {
                val captured = parse(packageName, title, segment, postedAt) ?: continue
                recognized = true
                val result = capture(captured)
                val kind = CaptureDiagnostics.kindOf(result)
                // Tin cũ trong thông báo gộp luôn "trùng" — chỉ ghi nhận cho tin mới nhất để nhật ký không bị nhiễu.
                if (kind != CaptureEventKind.DUPLICATE || segment == segments.last()) diagnostics.record(packageName, kind, postedAt)
                autoCategorize.afterCapture(result, captured)
                if (result.getOrNull() is CaptureOutcome.Saved) {
                    queueForSheet(captured, NotificationOrigin(packageName, title, segment.text, sbn.postTime))
                }
            }
            if (!recognized && registry.isKnownBank(packageName, title)) {
                diagnostics.record(packageName, CaptureEventKind.NOT_RECOGNIZED, postedAt)
            }
        }
    }

    /**
     * Chỉ giao dịch MỚI (đã qua DedupChecker) mới vào hàng đợi PENDING; id = băm thông báo nên thông báo bị
     * đăng lại cũng bị Room bỏ qua (IGNORE). Ghi DB trước rồi mới gọi WorkManager ⇒ mất mạng không mất giao dịch.
     */
    private suspend fun queueForSheet(captured: CapturedTransaction, origin: NotificationOrigin) {
        if (!sheetSync.enqueue(captured, origin)) return
        runCatching { scheduler.enqueueSheetSync() }.onFailure { AppLogger.w(TAG, "sheet sync schedule failed", it) }
    }

    /** null nếu không phải biến động số dư, hoặc là tin cũ hơn 24 giờ còn sót trong hội thoại SMS. */
    private fun parse(packageName: String, title: String, segment: NotificationSegment, postedAt: Long): CapturedTransaction? {
        val time = segment.time?.coerceAtMost(postedAt) ?: postedAt
        if (postedAt - time > MAX_SEGMENT_AGE) return null
        return registry.find(packageName, title, segment.text)?.parse(title, segment.text, time)
            ?.copy(origin = packageName, fingerprint = NotificationSegments.fingerprint(packageName, title, segment))
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private companion object {
        const val TAG = "BankListener"
        const val MAX_SEGMENT_AGE = 24 * 60 * 60 * 1000L
        const val IGNORED_FLAGS = Notification.FLAG_GROUP_SUMMARY or Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE
    }
}
