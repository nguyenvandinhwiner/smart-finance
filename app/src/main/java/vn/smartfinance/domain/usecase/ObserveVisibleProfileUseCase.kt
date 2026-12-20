package vn.smartfinance.domain.usecase

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import vn.smartfinance.domain.repository.CloudSyncRepository
import vn.smartfinance.domain.repository.ProfileRepository
import javax.inject.Inject

/**
 * Hồ sơ mà các màn hình *hiển thị số liệu* được phép đọc (D71). Sau khi người dùng đăng xuất Google,
 * trả về [SIGNED_OUT_PROFILE_ID] — không hồ sơ nào có id này nên mọi truy vấn rỗng và số liệu về 0;
 * đăng nhập lại thì trả về hồ sơ đang mở và số liệu tự cập nhật. Dữ liệu trên máy không bị xoá.
 * Luồng ghi dữ liệu (thêm giao dịch, chạy ngầm) vẫn dùng [ProfileRepository.observeActiveProfileId].
 */
class ObserveVisibleProfileUseCase @Inject constructor(
    private val profiles: ProfileRepository,
    private val cloud: CloudSyncRepository,
) {
    operator fun invoke(): Flow<Long> = combine(
        profiles.observeActiveProfileId().filterNotNull(),
        cloud.observeSettings().map { it.signedOut }.distinctUntilChanged(),
    ) { id, signedOut -> visibleId(id, signedOut) }.distinctUntilChanged()

    companion object {
        const val SIGNED_OUT_PROFILE_ID = -1L

        fun visibleId(activeId: Long, signedOut: Boolean): Long = if (signedOut) SIGNED_OUT_PROFILE_ID else activeId
    }
}
