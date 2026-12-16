package vn.smartfinance.domain.usecase

import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.model.AppFeature
import vn.smartfinance.domain.model.CategorySet
import vn.smartfinance.domain.model.ImportReport
import vn.smartfinance.domain.model.ProfilePurpose
import vn.smartfinance.domain.model.StorageMode
import vn.smartfinance.domain.repository.CloudSyncRepository
import vn.smartfinance.domain.repository.ExcelRepository
import vn.smartfinance.domain.repository.FeatureConfigRepository
import vn.smartfinance.domain.repository.ProfileRepository
import javax.inject.Inject

/** Lựa chọn của người dùng qua 3 bước Onboarding. */
data class OnboardingChoices(
    val profileName: String,
    val purpose: ProfilePurpose,
    /** Có tệp Excel ⇒ dùng bộ Chi tiết (phủ đủ 30 danh mục của tệp) rồi nhập dữ liệu. */
    val categorySet: CategorySet,
    val importUri: String?,
    val storageMode: StorageMode,
)

/** Kết quả: id hồ sơ mới và báo cáo nhập Excel (nếu có chọn tệp). Nhập lỗi không huỷ hồ sơ đã tạo. */
data class OnboardingResult(val profileId: Long, val importReport: AppResult<ImportReport>?)

class CompleteOnboardingUseCase @Inject constructor(
    private val profiles: ProfileRepository,
    private val features: FeatureConfigRepository,
    private val excel: ExcelRepository,
    private val cloud: CloudSyncRepository,
) {
    suspend operator fun invoke(choices: OnboardingChoices): AppResult<OnboardingResult> {
        val set = if (choices.importUri != null) CategorySet.DETAILED else choices.categorySet
        val created = profiles.createProfile(choices.profileName, choices.purpose, set)
        if (created !is AppResult.Success) return created as AppResult.Failure
        val profileId = created.data

        profiles.setActiveProfile(profileId)
        cloud.setStorageMode(choices.storageMode)
        if (choices.storageMode == StorageMode.GOOGLE_DRIVE) {
            features.setEnabled(profileId, AppFeature.DRIVE_SYNC, true)
        }
        val report = choices.importUri?.let { excel.importXlsx(profileId, it) }
        return AppResult.Success(OnboardingResult(profileId, report))
    }
}
