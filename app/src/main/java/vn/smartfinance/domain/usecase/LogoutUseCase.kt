package vn.smartfinance.domain.usecase

import kotlinx.coroutines.flow.first
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.core.common.map
import vn.smartfinance.domain.auth.AuthRepository
import vn.smartfinance.domain.model.DriveSyncSettings
import vn.smartfinance.domain.model.StorageMode
import vn.smartfinance.domain.repository.CloudSyncRepository
import vn.smartfinance.domain.repository.ProfileRepository
import javax.inject.Inject

/**
 * Đăng xuất tài khoản app (D99): nếu tài khoản đã kết nối Google Drive thì đồng bộ hồ sơ đang mở trước,
 * để người khác đăng nhập trên máy này vẫn không ảnh hưởng tới bản trên Drive. Dữ liệu trên máy giữ nguyên.
 * Sau [logout] người gọi phải khởi động lại app.
 */
class LogoutUseCase @Inject constructor(
    private val auth: AuthRepository,
    private val cloud: CloudSyncRepository,
    private val profiles: ProfileRepository,
) {
    /** null = chưa kết nối Drive, không cần đồng bộ. */
    suspend fun syncFirst(): AppResult<Unit>? {
        if (!shouldSync(cloud.observeSettings().first())) return null
        val profileId = profiles.observeActiveProfileId().first() ?: return null
        return cloud.syncNow(profileId).map { }
    }

    suspend fun logout(): AppResult<Unit> = auth.logout()

    companion object {
        fun shouldSync(settings: DriveSyncSettings): Boolean =
            settings.storageMode == StorageMode.GOOGLE_DRIVE && !settings.signedOut
    }
}
