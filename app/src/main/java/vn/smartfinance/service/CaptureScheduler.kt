package vn.smartfinance.service

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import vn.smartfinance.service.workers.BankRulesSyncWorker
import vn.smartfinance.service.workers.NotificationAccessWatchWorker
import vn.smartfinance.service.workers.PendingNoteReminderWorker
import vn.smartfinance.service.workers.ScreenshotScanWorker
import vn.smartfinance.service.workers.SyncTransactionWorker
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lên lịch công việc nền của Quét tự động (không dùng foreground service):
 * - Nhắc ghi chú: OneTimeWork tự lên lịch lại mỗi ngày đúng giờ cài đặt (D23).
 * - Quét ảnh chụp màn hình: OneTimeWork mỗi ngày một lần đúng giờ cài đặt, khi pin không yếu (D80).
 * - Đồng bộ quy tắc ngân hàng từ xa: PeriodicWork 1 ngày, chỉ khi có mạng.
 * - Đẩy giao dịch lên Google Sheets: OneTimeWork khi có mạng, backoff luỹ thừa (D105) — độc lập với cờ Quét tự động.
 * - Canh quyền Truy cập thông báo: PeriodicWork 30 phút + OneTimeWork ngay khi trình đọc bị ngắt (D106).
 */
@Singleton
class CaptureScheduler @Inject constructor(@ApplicationContext private val context: Context) {
    private val workManager get() = WorkManager.getInstance(context)

    /** REPLACE: đổi giờ nhắc có hiệu lực ngay. Worker tự gọi lại hàm này ở cuối lần chạy. */
    fun scheduleReminder(hour: Int, minute: Int) {
        val delay = ReminderSchedule.delayUntilNext(ZonedDateTime.now(), hour, minute)
        val request = OneTimeWorkRequestBuilder<PendingNoteReminderWorker>()
            .setInitialDelay(delay.toMillis(), TimeUnit.MILLISECONDS)
            .build()
        workManager.enqueueUniqueWork(REMINDER, ExistingWorkPolicy.REPLACE, request)
    }

    /** REPLACE: đổi giờ quét có hiệu lực ngay. Worker tự gọi lại hàm này ở cuối lần chạy. */
    fun scheduleScreenshotScan(hour: Int, minute: Int) {
        val delay = ReminderSchedule.delayUntilNext(ZonedDateTime.now(), hour, minute)
        val request = OneTimeWorkRequestBuilder<ScreenshotScanWorker>()
            .setInitialDelay(delay.toMillis(), TimeUnit.MILLISECONDS)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
            .build()
        workManager.enqueueUniqueWork(SCREENSHOTS, ExistingWorkPolicy.REPLACE, request)
    }

    fun scheduleRulesSync() {
        val request = PeriodicWorkRequestBuilder<BankRulesSyncWorker>(1, TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        workManager.enqueueUniquePeriodicWork(RULES_SYNC, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    /**
     * APPEND_OR_REPLACE: worker đang chạy thì lượt mới nối đuôi (dòng vừa thêm không bị lỡ),
     * chuỗi cũ đã hỏng/huỷ thì thay bằng lượt mới.
     */
    fun enqueueSheetSync() {
        val request = OneTimeWorkRequestBuilder<SyncTransactionWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, SHEET_BACKOFF_SECONDS, TimeUnit.SECONDS)
            .build()
        workManager.enqueueUniqueWork(SHEET_SYNC, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    /** KEEP: không dời lịch mỗi lần mở app. */
    fun scheduleAccessWatch() {
        val request = PeriodicWorkRequestBuilder<NotificationAccessWatchWorker>(ACCESS_WATCH_MINUTES, TimeUnit.MINUTES).build()
        workManager.enqueueUniquePeriodicWork(ACCESS_WATCH, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    /** Sau khi trình đọc bị ngắt, tiến trình có thể chết ngay ⇒ để WorkManager kiểm tra lại quyền sau vài giây. */
    fun checkAccessSoon() {
        val request = OneTimeWorkRequestBuilder<NotificationAccessWatchWorker>()
            .setInitialDelay(ACCESS_RECHECK_SECONDS, TimeUnit.SECONDS)
            .build()
        workManager.enqueueUniqueWork(ACCESS_RECHECK, ExistingWorkPolicy.REPLACE, request)
    }

    fun cancelScreenshotScan() {
        workManager.cancelUniqueWork(SCREENSHOTS)
    }

    fun cancelRulesSync() {
        workManager.cancelUniqueWork(RULES_SYNC)
    }

    fun cancelAll() {
        listOf(REMINDER, SCREENSHOTS, RULES_SYNC, ACCESS_WATCH, ACCESS_RECHECK).forEach(workManager::cancelUniqueWork)
    }

    private companion object {
        const val REMINDER = "capture_pending_reminder"
        const val SCREENSHOTS = "capture_screenshot_watch"
        const val RULES_SYNC = "capture_bank_rules_sync"
        const val SHEET_SYNC = "sheets_transaction_sync"
        const val SHEET_BACKOFF_SECONDS = 30L
        const val ACCESS_WATCH = "capture_notification_access_watch"
        const val ACCESS_RECHECK = "capture_notification_access_recheck"
        const val ACCESS_WATCH_MINUTES = 30L
        const val ACCESS_RECHECK_SECONDS = 5L
    }
}
