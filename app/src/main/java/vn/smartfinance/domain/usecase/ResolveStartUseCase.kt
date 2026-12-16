package vn.smartfinance.domain.usecase

import kotlinx.coroutines.flow.first
import vn.smartfinance.domain.repository.ProfileRepository
import javax.inject.Inject

/** Màn hình khởi đầu: chưa có hồ sơ nào ⇒ Onboarding; có ⇒ vào app với hồ sơ hợp lệ. */
sealed interface StartDestination {
    data object Onboarding : StartDestination
    data class Main(val profileId: Long) : StartDestination
}

/**
 * Quyết định điểm vào. Nếu hồ sơ đang chọn không còn (vd sau khi khôi phục bản sao lưu từ máy khác)
 * thì tự chọn hồ sơ đầu tiên.
 */
class ResolveStartUseCase @Inject constructor(private val profiles: ProfileRepository) {
    suspend operator fun invoke(): StartDestination {
        val all = profiles.observeProfiles().first()
        if (all.isEmpty()) return StartDestination.Onboarding
        val active = profiles.observeActiveProfileId().first()
        val chosen = all.firstOrNull { it.id == active } ?: all.first()
        if (chosen.id != active) profiles.setActiveProfile(chosen.id)
        return StartDestination.Main(chosen.id)
    }
}
