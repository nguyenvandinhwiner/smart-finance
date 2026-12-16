package vn.smartfinance.service

import android.content.Context
import android.provider.MediaStore
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import vn.smartfinance.service.workers.BankRulesSyncWorker
import vn.smartfinance.service.workers.PendingNoteReminderWorker
import vn.smartfinance.service.workers.ScreenshotScanWorker
import java.time.Duration
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lên lịch công việc nền của Quét tự động (không dùng foreground service):
 * - Nhắc ghi chú: OneTimeWork tự lên lịch lại mỗi ngày đúng giờ cài đặt (D23).
 * - Theo dõi ảnh chụp màn hình: OneTimeWork với content-URI trigger của MediaStore, chạy xong thì gài lại.
 * - Đồng bộ quy tắc ngân hàng từ xa: PeriodicWork 1 ngày, chỉ khi có mạng.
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

    fun armScreenshotWatcher(policy: ExistingWorkPolicy) {
        val constraints = Constraints.Builder()
            .addContentUriTrigger(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true)
            .setTriggerContentUpdateDelay(Duration.ofSeconds(TRIGGER_DELAY_SECONDS))
            .setTriggerContentMaxDelay(Duration.ofSeconds(TRIGGER_MAX_DELAY_SECONDS))
            .build()
        val request = OneTimeWorkRequestBuilder<ScreenshotScanWorker>().setConstraints(constraints).build()
        workManager.enqueueUniqueWork(SCREENSHOTS, policy, request)
    }

    fun scheduleRulesSync() {
        val request = PeriodicWorkRequestBuilder<BankRulesSyncWorker>(1, TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        workManager.enqueueUniquePeriodicWork(RULES_SYNC, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun cancelScreenshotWatcher() {
        workManager.cancelUniqueWork(SCREENSHOTS)
    }

    fun cancelRulesSync() {
        workManager.cancelUniqueWork(RULES_SYNC)
    }

    fun cancelAll() {
        listOf(REMINDER, SCREENSHOTS, RULES_SYNC).forEach(workManager::cancelUniqueWork)
    }

    private companion object {
        const val REMINDER = "capture_pending_reminder"
        const val SCREENSHOTS = "capture_screenshot_watch"
        const val RULES_SYNC = "capture_bank_rules_sync"
        const val TRIGGER_DELAY_SECONDS = 5L
        const val TRIGGER_MAX_DELAY_SECONDS = 30L
    }
}
