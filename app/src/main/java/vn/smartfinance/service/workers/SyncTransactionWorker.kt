package vn.smartfinance.service.workers

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import vn.smartfinance.core.logging.AppLogger
import vn.smartfinance.data.sheets.SheetSyncRepository
import vn.smartfinance.data.sheets.SheetSyncRun

/**
 * Đẩy hàng đợi `sheet_sync_queue` lên Google Sheets. Chỉ chạy khi có mạng (constraint ở `CaptureScheduler`);
 * lô lỗi ⇒ `Result.retry()` để WorkManager lùi thời gian theo BackoffPolicy.EXPONENTIAL.
 */
@HiltWorker
class SyncTransactionWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val sync: SheetSyncRepository,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val run = runCatching { sync.syncPending() }
            .onFailure { AppLogger.w(TAG, "sync failed", it) }
            .getOrDefault(SheetSyncRun.RETRY)
        return when {
            run != SheetSyncRun.RETRY -> Result.success()
            runAttemptCount < MAX_ATTEMPTS -> Result.retry()
            else -> Result.failure() // dòng lỗi vẫn ở hàng đợi; lần bắt giao dịch kế tiếp hoặc "Đồng bộ ngay" sẽ gửi lại
        }
    }

    private companion object {
        const val TAG = "SyncTransactionWorker"
        const val MAX_ATTEMPTS = SheetSyncRepository.MAX_RETRIES
    }
}
