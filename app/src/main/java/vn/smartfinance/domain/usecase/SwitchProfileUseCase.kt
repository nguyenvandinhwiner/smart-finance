package vn.smartfinance.domain.usecase

import kotlinx.coroutines.flow.first
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.repository.ProfileRepository
import javax.inject.Inject

/** Chuyển nhanh sang hồ sơ khác (Cá nhân, Gia đình, Quỹ nhóm…) sau khi kiểm tra hồ sơ tồn tại. */
class SwitchProfileUseCase @Inject constructor(
    private val profiles: ProfileRepository,
) {
    suspend operator fun invoke(profileId: Long): AppResult<Unit> {
        val exists = profiles.observeProfiles().first().any { it.id == profileId }
        return if (exists) profiles.setActiveProfile(profileId) else AppResult.Failure(AppError.NotFound)
    }
}
