package vn.smartfinance.ui.feature.onboarding

import vn.smartfinance.domain.model.DriveSyncSettings
import vn.smartfinance.domain.model.ImportReport
import vn.smartfinance.domain.model.ProfilePurpose
import vn.smartfinance.domain.model.StorageMode

enum class CategoryChoice { BASIC, DETAILED, IMPORT_EXCEL }

data class OnboardingUiState(
    val step: Int = 0,
    val profileName: String = ProfilePurpose.PERSONAL.defaultName(),
    val purpose: ProfilePurpose = ProfilePurpose.PERSONAL,
    val categoryChoice: CategoryChoice = CategoryChoice.BASIC,
    val importUri: String? = null,
    val importFileName: String? = null,
    val storageMode: StorageMode = StorageMode.OFFLINE,
    val folderPath: String = DriveSyncSettings.DEFAULT_DRIVE_FOLDER,
    val driveConnected: Boolean = false,
    val driveEmail: String? = null,
    val busy: Boolean = false,
    val message: String? = null,
    val importReport: ImportReport? = null,
    /** Hồ sơ đã được tạo — không cho bấm "Hoàn tất" lần nữa (tránh tạo trùng hồ sơ). */
    val profileCreated: Boolean = false,
    val finished: Boolean = false,
    val restartRequired: Boolean = false,
) {
    val canContinue: Boolean
        get() = when (step) {
            0 -> profileName.isNotBlank()
            1 -> categoryChoice != CategoryChoice.IMPORT_EXCEL || importUri != null
            else -> storageMode == StorageMode.OFFLINE || driveConnected
        }
}

fun ProfilePurpose.defaultName(): String = when (this) {
    ProfilePurpose.PERSONAL -> "Cá nhân"
    ProfilePurpose.FAMILY -> "Gia đình"
    ProfilePurpose.GROUP_FUND -> "Quỹ nhóm"
}

fun ProfilePurpose.description(): String = when (this) {
    ProfilePurpose.PERSONAL -> "Thu chi, tiết kiệm và sổ nợ của riêng bạn"
    ProfilePurpose.FAMILY -> "Chi tiêu chung của cả nhà"
    ProfilePurpose.GROUP_FUND -> "Quỹ lớp, quỹ hội nhóm, chia tiền chung"
}
