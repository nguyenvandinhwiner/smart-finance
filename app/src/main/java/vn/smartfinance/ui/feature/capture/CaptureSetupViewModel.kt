package vn.smartfinance.ui.feature.capture

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.model.AppFeature
import vn.smartfinance.domain.model.CaptureSettings
import vn.smartfinance.domain.repository.BankRulesRepository
import vn.smartfinance.domain.repository.CaptureSettingsRepository
import vn.smartfinance.domain.repository.FeatureConfigRepository
import vn.smartfinance.domain.repository.ProfileRepository
import vn.smartfinance.service.CaptureCoordinator
import vn.smartfinance.service.CaptureDiagnostics
import vn.smartfinance.service.CaptureDiagnosticsState
import javax.inject.Inject

data class CaptureSetupUiState(
    val enabled: Boolean = false,
    val settings: CaptureSettings = CaptureSettings(),
    val banks: List<String> = emptyList(),
    val syncing: Boolean = false,
    val message: String? = null,
    val diagnostics: CaptureDiagnosticsState = CaptureDiagnosticsState(),
)

/** Màn Thiết lập Quét tự động: bật/tắt, giờ nhắc, OCR ảnh chụp màn hình, URL quy tắc ngân hàng. */
@HiltViewModel
class CaptureSetupViewModel @Inject constructor(
    profiles: ProfileRepository,
    private val features: FeatureConfigRepository,
    private val settings: CaptureSettingsRepository,
    private val rules: BankRulesRepository,
    private val coordinator: CaptureCoordinator,
    diagnostics: CaptureDiagnostics,
) : ViewModel() {
    private val _state = MutableStateFlow(CaptureSetupUiState(banks = rules.supportedBanks()))
    val state: StateFlow<CaptureSetupUiState> = _state.asStateFlow()
    private var profileId: Long? = null
    private val errors = CoroutineExceptionHandler { _, _ -> _state.update { it.copy(syncing = false, message = "Đã xảy ra lỗi") } }

    /** Quyền Truy cập thông báo ở lần quay lại màn trước; null = chưa đọc lần nào. */
    private var hadAccess: Boolean? = null

    init {
        viewModelScope.launch(errors) { diagnostics.state.collect { d -> _state.update { it.copy(diagnostics = d) } } }
        viewModelScope.launch(errors) {
            profiles.observeActiveProfileId().filterNotNull().distinctUntilChanged().collectLatest { id ->
                profileId = id
                combine(features.observeFeatures(id), settings.observe()) { flags, s -> flags to s }.collect { (flags, s) ->
                    _state.update { it.copy(enabled = flags[AppFeature.BANK_NOTIFICATION_SCAN] == true, settings = s) }
                }
            }
        }
    }

    /** Quay lại màn (vd sau khi cấp quyền ở Cài đặt hệ thống): áp lại lịch chạy ngầm, cập nhật danh sách ngân hàng. */
    fun onResume(notificationAccess: Boolean) {
        coordinator.refresh()
        _state.update { it.copy(banks = rules.supportedBanks()) }
        // Vừa cấp quyền đọc thông báo mà công tắc còn tắt ⇒ bật luôn (trước đây dễ quên ⇒ không nhận giao dịch nào).
        if (hadAccess == false && notificationAccess && !_state.value.enabled) {
            setEnabled(true)
            _state.update { it.copy(message = "Đã bật Quét tự động") }
        }
        hadAccess = notificationAccess
    }

    fun setEnabled(enabled: Boolean) = launchResult { features.setEnabled(profileId ?: return@launchResult null, AppFeature.BANK_NOTIFICATION_SCAN, enabled) }

    fun setScreenshotOcr(enabled: Boolean) = launchResult { settings.setScreenshotOcrEnabled(enabled) }

    fun setReminderTime(hour: Int, minute: Int) = launchResult { settings.setReminderTime(hour, minute) }

    fun setScreenshotScanTime(hour: Int, minute: Int) = launchResult { settings.setScreenshotScanTime(hour, minute) }

    fun saveRemoteUrl(url: String) {
        val clean = url.trim()
        viewModelScope.launch(errors) {
            settings.setRemoteRulesUrl(clean.ifEmpty { null })
            if (clean.isEmpty()) {
                _state.update { it.copy(message = "Đã tắt cập nhật quy tắc từ xa") }
                return@launch
            }
            _state.update { it.copy(syncing = true) }
            val message = when (val r = rules.refreshRemote(clean)) {
                is AppResult.Success -> "Đã tải ${r.data} quy tắc ngân hàng"
                is AppResult.Failure -> describe(r.error)
            }
            _state.update { it.copy(syncing = false, message = message, banks = rules.supportedBanks()) }
        }
    }

    fun showMessage(message: String) = _state.update { it.copy(message = message) }

    fun consumeMessage() = _state.update { it.copy(message = null) }

    private fun launchResult(block: suspend () -> AppResult<Unit>?) {
        viewModelScope.launch(errors) {
            val result = block()
            if (result is AppResult.Failure) _state.update { it.copy(message = describe(result.error)) }
        }
    }

    private fun describe(error: AppError): String = when (error) {
        is AppError.Validation -> error.reason
        is AppError.Network -> "Không tải được (lỗi mạng${error.code?.let { " $it" } ?: ""})"
        else -> "Không lưu được cài đặt"
    }
}
