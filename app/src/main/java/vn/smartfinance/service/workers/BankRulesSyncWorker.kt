package vn.smartfinance.service.workers

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.repository.BankRulesRepository
import vn.smartfinance.domain.repository.CaptureSettingsRepository

/** Cập nhật quy tắc ngân hàng từ URL cấu hình (1 lần/ngày khi có mạng); lỗi mạng ⇒ thử lại sau. */
@HiltWorker
class BankRulesSyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val settings: CaptureSettingsRepository,
    private val rules: BankRulesRepository,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val url = settings.observe().first().remoteRulesUrl ?: return Result.success()
        val result = rules.refreshRemote(url)
        return if (result is AppResult.Failure && result.error is AppError.Network && runAttemptCount < MAX_RETRIES) {
            Result.retry()
        } else {
            Result.success()
        }
    }

    private companion object {
        const val MAX_RETRIES = 3
    }
}
