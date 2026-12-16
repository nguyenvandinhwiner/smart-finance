package vn.smartfinance.service.workers

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import vn.smartfinance.core.logging.AppLogger
import vn.smartfinance.domain.model.AppFeature
import vn.smartfinance.domain.repository.CaptureSettingsRepository
import vn.smartfinance.domain.repository.FeatureConfigRepository
import vn.smartfinance.domain.repository.ProfileRepository
import vn.smartfinance.domain.repository.TransactionRepository
import vn.smartfinance.service.CaptureNotifications
import vn.smartfinance.service.CaptureScheduler

/** Nhắc hằng ngày (mặc định 21:30): gửi thông báo tổng hợp giao dịch PENDING_NOTE rồi hẹn lần sau. */
@HiltWorker
class PendingNoteReminderWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val profiles: ProfileRepository,
    private val features: FeatureConfigRepository,
    private val transactions: TransactionRepository,
    private val settings: CaptureSettingsRepository,
    private val scheduler: CaptureScheduler,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        try {
            notifyPending()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLogger.w(TAG, "reminder failed", e)
        }
        // Hẹn lần kế tiếp SAU cùng: REPLACE có thể dừng chính worker này, khi đó việc chính đã xong.
        val current = settings.observe().first()
        scheduler.scheduleReminder(current.reminderHour, current.reminderMinute)
        return Result.success()
    }

    private suspend fun notifyPending() {
        val profileId = profiles.observeActiveProfileId().first() ?: return
        if (features.observeFeatures(profileId).first()[AppFeature.BANK_NOTIFICATION_SCAN] != true) return
        CaptureNotifications.showPendingSummary(applicationContext, transactions.observePendingNotes(profileId).first())
    }

    private companion object {
        const val TAG = "PendingReminder"
    }
}
