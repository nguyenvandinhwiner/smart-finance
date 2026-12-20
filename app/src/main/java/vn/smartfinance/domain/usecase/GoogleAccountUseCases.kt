package vn.smartfinance.domain.usecase

import kotlinx.coroutines.flow.first
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.model.AppFeature
import vn.smartfinance.domain.repository.CloudSyncRepository
import vn.smartfinance.domain.repository.FeatureConfigRepository
import vn.smartfinance.domain.repository.ProfileRepository
import javax.inject.Inject

/**
 * Đăng nhập / đăng xuất tài khoản Google (Drive) dùng chung cho tab Cài đặt và màn Dữ Liệu:
 * đổi trạng thái kết nối luôn đi kèm bật/tắt cờ DRIVE_SYNC của hồ sơ đang mở.
 */
class GoogleAccountUseCases @Inject constructor(
    private val cloud: CloudSyncRepository,
    private val profiles: ProfileRepository,
    private val features: FeatureConfigRepository,
) {
    /** Gọi sau khi người dùng đã chọn tài khoản và cấp quyền; đổi tài khoản cũng đi qua đây. */
    suspend fun connect(email: String?): AppResult<Unit> = cloud.connect(email).also { if (it is AppResult.Success) setSync(true) }

    /** Quên tài khoản, về chế độ chỉ lưu trên máy. Dữ liệu trên máy và tệp trên Drive đều giữ nguyên. */
    suspend fun signOut(): AppResult<Unit> = cloud.disconnect().also { if (it is AppResult.Success) setSync(false) }

    private suspend fun setSync(enabled: Boolean) {
        profiles.observeActiveProfileId().first()?.let { features.setEnabled(it, AppFeature.DRIVE_SYNC, enabled) }
    }
}
