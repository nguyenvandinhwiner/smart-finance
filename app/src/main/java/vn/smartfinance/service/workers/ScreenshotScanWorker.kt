package vn.smartfinance.service.workers

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import vn.smartfinance.core.common.getOrNull
import vn.smartfinance.core.logging.AppLogger
import vn.smartfinance.data.ocr.ScreenshotReceiptScanner
import vn.smartfinance.data.preferences.CaptureSettingsStore
import vn.smartfinance.domain.usecase.AutoCategorizeUseCase
import vn.smartfinance.domain.usecase.CaptureTransactionUseCase
import vn.smartfinance.service.CaptureScheduler

/**
 * Chạy khi MediaStore có ảnh mới: OCR các ảnh chụp màn hình mới (tối đa [MAX_PER_RUN]),
 * ảnh nào là biên lai chuyển khoản thì ghi giao dịch (qua DedupChecker), rồi gài lại trigger.
 */
@HiltWorker
class ScreenshotScanWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val scanner: ScreenshotReceiptScanner,
    private val store: CaptureSettingsStore,
    private val capture: CaptureTransactionUseCase,
    private val autoCategorize: AutoCategorizeUseCase,
    private val scheduler: CaptureScheduler,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        try {
            scanNew()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLogger.w(TAG, "scan failed", e)
        }
        if (store.observe().first().screenshotOcrEnabled) scheduler.armScreenshotWatcher(ExistingWorkPolicy.REPLACE)
        return Result.success()
    }

    private suspend fun scanNew() {
        if (!scanner.hasImagePermission()) return
        val since = store.lastScreenshotSeconds()
            ?: scanner.latestAddedSeconds().getOrNull()?.also { store.setLastScreenshotSeconds(it) }
            ?: return
        val refs = scanner.newScreenshots(since, MAX_PER_RUN).getOrNull().orEmpty()
        for (ref in refs) {
            scanner.scan(ref).getOrNull()?.let { autoCategorize.afterCapture(capture(it), it) }
            store.setLastScreenshotSeconds(ref.addedAtSeconds)
        }
    }

    private companion object {
        const val TAG = "ScreenshotScan"
        const val MAX_PER_RUN = 10
    }
}
