package vn.smartfinance.service.workers

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.core.logging.AppLogger
import vn.smartfinance.domain.repository.CloudSyncRepository
import vn.smartfinance.domain.repository.ProfileRepository

/**
 * Tải tệp Excel của hồ sơ đang dùng lên Google Drive (hẹn bởi `DriveAutoSync`, D109). Đã ngắt Drive/đăng xuất ⇒ bỏ qua;
 * cần cấp lại quyền ⇒ dừng (không thử lại vô ích); lỗi mạng ⇒ thử lại theo backoff.
 */
@HiltWorker
class DriveSyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val profiles: ProfileRepository,
    private val cloud: CloudSyncRepository,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = try {
        val profileId = profiles.observeActiveProfileId().first()
        if (profileId == null || !cloud.observeSettings().first().autoSyncEnabled) {
            Result.success()
        } else {
            when (val r = cloud.syncNow(profileId)) {
                is AppResult.Success -> Result.success()
                is AppResult.Failure -> onFailure(r.error)
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AppLogger.w(TAG, "drive sync failed", e)
        retryOrFail()
    }

    private fun onFailure(error: AppError): Result {
        AppLogger.w(TAG, "drive sync failed: ${error::class.simpleName}")
        return if (error is AppError.AuthRequired) Result.failure() else retryOrFail()
    }

    private fun retryOrFail(): Result = if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure()

    private companion object {
        const val TAG = "DriveSyncWorker"
        const val MAX_ATTEMPTS = 5
    }
}
