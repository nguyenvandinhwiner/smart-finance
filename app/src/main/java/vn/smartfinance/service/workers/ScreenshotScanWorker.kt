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
import vn.smartfinance.data.preferences.CaptureSettingsStore
import vn.smartfinance.service.CaptureScheduler
import vn.smartfinance.service.ReceiptScanRunner

/**
 * Chạy mỗi ngày một lần đúng giờ cài đặt: OCR ảnh biên lai mới kể từ lần trước ([ReceiptScanRunner]; ảnh chụp màn
 * hình + thư mục app ngân hàng/ví, D107), ảnh nào là biên lai thì ghi giao dịch (qua DedupChecker), rồi hẹn lần sau.
 */
@HiltWorker
class ScreenshotScanWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val runner: ReceiptScanRunner,
    private val store: CaptureSettingsStore,
    private val scheduler: CaptureScheduler,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        try {
            runner.scanNewSinceLastRun()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLogger.w(TAG, "scan failed", e)
        }
        // Hẹn lần kế tiếp SAU cùng: REPLACE có thể dừng chính worker này, khi đó việc chính đã xong.
        val current = store.observe().first()
        if (current.screenshotOcrEnabled) scheduler.scheduleScreenshotScan(current.screenshotScanHour, current.screenshotScanMinute)
        return Result.success()
    }

    private companion object {
        const val TAG = "ScreenshotScan"
    }
}
