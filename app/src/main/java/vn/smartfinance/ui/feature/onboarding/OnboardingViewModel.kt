package vn.smartfinance.ui.feature.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.model.CategorySet
import vn.smartfinance.domain.model.ProfilePurpose
import vn.smartfinance.domain.model.StorageMode
import vn.smartfinance.domain.repository.CloudSyncRepository
import vn.smartfinance.domain.repository.DatabaseBackupRepository
import vn.smartfinance.domain.usecase.CompleteOnboardingUseCase
import vn.smartfinance.domain.usecase.OnboardingChoices
import vn.smartfinance.ui.components.toMessage
import javax.inject.Inject

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val completeOnboarding: CompleteOnboardingUseCase,
    private val cloud: CloudSyncRepository,
    private val backup: DatabaseBackupRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(OnboardingUiState())
    val state: StateFlow<OnboardingUiState> = _state.asStateFlow()

    private val errors = CoroutineExceptionHandler { _, _ ->
        _state.update { it.copy(busy = false, message = "Đã xảy ra lỗi không mong muốn") }
    }

    init {
        // Thư mục Drive mặc định theo tài khoản đăng nhập (D99).
        viewModelScope.launch(errors) {
            val folder = cloud.observeSettings().first().folderPath
            _state.update { it.copy(folderPath = folder) }
        }
    }

    fun next() = _state.update { if (it.canContinue) it.copy(step = (it.step + 1).coerceAtMost(LAST_STEP)) else it }
    fun back() = _state.update { it.copy(step = (it.step - 1).coerceAtLeast(0)) }
    fun dismissMessage() = _state.update { it.copy(message = null) }

    fun setName(name: String) = _state.update { it.copy(profileName = name.take(MAX_NAME)) }

    /** Đổi mục đích: nếu tên vẫn là tên gợi ý mặc định thì đổi theo. */
    fun setPurpose(purpose: ProfilePurpose) = _state.update {
        val keepCustom = it.profileName.isNotBlank() && it.profileName != it.purpose.defaultName()
        it.copy(purpose = purpose, profileName = if (keepCustom) it.profileName else purpose.defaultName())
    }

    fun setCategoryChoice(choice: CategoryChoice) = _state.update { it.copy(categoryChoice = choice) }

    fun setImportFile(uri: String, displayName: String?) = _state.update {
        it.copy(categoryChoice = CategoryChoice.IMPORT_EXCEL, importUri = uri, importFileName = displayName)
    }

    fun setStorageMode(mode: StorageMode) = _state.update { it.copy(storageMode = mode) }
    fun setFolderPath(path: String) = _state.update { it.copy(folderPath = path) }

    /** Người dùng đã cấp quyền Drive ở màn hình hệ thống ⇒ kiểm tra token và tạo sẵn thư mục. */
    fun onDriveAuthorized(email: String?) = runBusy {
        val saved = cloud.setFolderPath(_state.value.folderPath)
        val result = if (saved is AppResult.Failure) saved else cloud.connect(email)
        _state.update {
            when (result) {
                is AppResult.Success -> it.copy(driveConnected = true, driveEmail = email)
                is AppResult.Failure -> it.copy(message = result.error.toMessage())
            }
        }
    }

    fun onDriveAuthFailed(message: String) = _state.update { it.copy(message = message) }

    fun finish() = runBusy {
        val s = _state.value
        if (s.storageMode == StorageMode.GOOGLE_DRIVE) cloud.setFolderPath(s.folderPath)
        val choices = OnboardingChoices(
            profileName = s.profileName,
            purpose = s.purpose,
            categorySet = if (s.categoryChoice == CategoryChoice.DETAILED) CategorySet.DETAILED else CategorySet.BASIC,
            importUri = s.importUri.takeIf { s.categoryChoice == CategoryChoice.IMPORT_EXCEL },
            storageMode = s.storageMode,
        )
        when (val result = completeOnboarding(choices)) {
            is AppResult.Failure -> _state.update { it.copy(message = result.error.toMessage()) }
            is AppResult.Success -> _state.update {
                val report = result.data.importReport
                it.copy(
                    importReport = (report as? AppResult.Success)?.data,
                    message = (report as? AppResult.Failure)?.error?.toMessage()?.let { e -> "Đã tạo hồ sơ nhưng nhập Excel lỗi: $e" },
                    finished = report == null,
                    profileCreated = true,
                )
            }
        }
    }

    /** Đóng báo cáo nhập ⇒ vào ứng dụng. */
    fun acknowledgeReport() = _state.update { it.copy(importReport = null, message = null, finished = true) }

    fun restore(uri: String, password: CharArray) = runBusy {
        val result = backup.restore(uri, password)
        password.fill(' ')
        _state.update {
            when (result) {
                is AppResult.Success -> it.copy(restartRequired = true)
                is AppResult.Failure -> it.copy(message = result.error.toMessage())
            }
        }
    }

    private fun runBusy(block: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true) }
        viewModelScope.launch(errors) {
            block()
            _state.update { it.copy(busy = false) }
        }
    }

    private companion object {
        const val LAST_STEP = 2
        const val MAX_NAME = 40
    }
}
