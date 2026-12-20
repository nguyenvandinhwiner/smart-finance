package vn.smartfinance.service

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.core.common.getOrNull
import vn.smartfinance.core.logging.AppLogger
import vn.smartfinance.data.ocr.ScreenshotReceiptScanner
import vn.smartfinance.data.ocr.ScreenshotRef
import vn.smartfinance.data.preferences.CaptureSettingsStore
import vn.smartfinance.domain.usecase.AutoCategorizeUseCase
import vn.smartfinance.domain.usecase.CaptureOutcome
import vn.smartfinance.domain.usecase.CaptureTransactionUseCase
import javax.inject.Inject
import javax.inject.Singleton

/** Kết quả một lượt quét ảnh — chỉ số đếm, không chứa nội dung/số tiền. */
data class ReceiptScanReport(
    val images: Int = 0,
    val saved: Int = 0,
    val duplicates: Int = 0,
    val notReceipts: Int = 0,
    val failed: Int = 0,
    val limitedAccess: Boolean = false,
    val reachedLimit: Boolean = false,
)

/**
 * Quét ảnh biên lai (D107) dùng chung cho lịch tự động hằng ngày và nút "Quét ảnh" trong ngày/tuần.
 * Mỗi ảnh đi qua CaptureTransactionUseCase (chống trùng với khoản đã bắt từ thông báo). Mutex: không chạy 2 lượt cùng lúc.
 */
@Singleton
class ReceiptScanRunner @Inject constructor(
    private val scanner: ScreenshotReceiptScanner,
    private val store: CaptureSettingsStore,
    private val capture: CaptureTransactionUseCase,
    private val autoCategorize: AutoCategorizeUseCase,
) {
    private val mutex = Mutex()

    fun hasImagePermission() = scanner.hasImagePermission()

    /** Quét tay mọi ảnh biên lai thêm từ [fromMillis] (mới nhất trước, tối đa [MAX_MANUAL] ảnh). */
    suspend fun scanSince(fromMillis: Long, onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }): AppResult<ReceiptScanReport> {
        if (!scanner.hasImagePermission()) return AppResult.Failure(AppError.Validation("Chưa cấp quyền đọc ảnh"))
        return mutex.withLock {
            val refs = when (val r = scanner.receiptImages(fromMillis / MILLIS - 1, MAX_MANUAL + 1, newestFirst = true)) {
                is AppResult.Success -> r.data
                is AppResult.Failure -> return@withLock r
            }
            val report = scan(refs.take(MAX_MANUAL), userInitiated = true) { done, total -> onProgress(done, total) }
            AppResult.Success(report.copy(limitedAccess = scanner.hasLimitedImageAccess(), reachedLimit = refs.size > MAX_MANUAL))
        }
    }

    /** Lịch tự động: ảnh mới kể từ lần trước (cũ trước), dời mốc sau từng ảnh để lỗi giữa chừng không quét lại. */
    suspend fun scanNewSinceLastRun(): ReceiptScanReport {
        if (!scanner.hasImagePermission()) return ReceiptScanReport()
        return mutex.withLock {
            val since = store.lastScreenshotSeconds()
                ?: scanner.latestAddedSeconds().getOrNull()?.also { store.setLastScreenshotSeconds(it) }
                ?: return@withLock ReceiptScanReport()
            val refs = scanner.receiptImages(since, MAX_AUTO).getOrNull().orEmpty()
            scan(refs, userInitiated = false) { done, _ -> store.setLastScreenshotSeconds(refs[done - 1].addedAtSeconds) }
        }
    }

    private suspend fun scan(
        refs: List<ScreenshotRef>,
        userInitiated: Boolean,
        onProgress: suspend (done: Int, total: Int) -> Unit,
    ): ReceiptScanReport {
        var report = ReceiptScanReport(images = refs.size)
        refs.forEachIndexed { index, ref ->
            report = report.add(scanOne(ref, userInitiated))
            onProgress(index + 1, refs.size)
        }
        return report
    }

    private suspend fun scanOne(ref: ScreenshotRef, userInitiated: Boolean): Kind = try {
        when (val parsed = scanner.scan(ref)) {
            is AppResult.Failure -> Kind.FAILED
            is AppResult.Success -> parsed.data?.let { captured ->
                val result = capture(captured, userInitiated)
                autoCategorize.afterCapture(result, captured)
                when (result.getOrNull()) {
                    is CaptureOutcome.Saved -> Kind.SAVED
                    CaptureOutcome.Duplicate -> Kind.DUPLICATE
                    else -> Kind.FAILED
                }
            } ?: Kind.NOT_RECEIPT
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AppLogger.w(TAG, "scan image failed", e)
        Kind.FAILED
    }

    private enum class Kind { SAVED, DUPLICATE, NOT_RECEIPT, FAILED }

    private fun ReceiptScanReport.add(kind: Kind) = when (kind) {
        Kind.SAVED -> copy(saved = saved + 1)
        Kind.DUPLICATE -> copy(duplicates = duplicates + 1)
        Kind.NOT_RECEIPT -> copy(notReceipts = notReceipts + 1)
        Kind.FAILED -> copy(failed = failed + 1)
    }

    private companion object {
        const val TAG = "ReceiptScan"
        const val MILLIS = 1000L
        const val MAX_AUTO = 50
        const val MAX_MANUAL = 150
    }
}
