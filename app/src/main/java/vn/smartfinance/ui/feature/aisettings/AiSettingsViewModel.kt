package vn.smartfinance.ui.feature.aisettings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.ai.AiEndpoint
import vn.smartfinance.domain.ai.AiMode
import vn.smartfinance.domain.ai.AiOrchestrator
import vn.smartfinance.domain.ai.AiProviderId
import vn.smartfinance.domain.ai.AiProviderSettings
import vn.smartfinance.domain.ai.AiSettings
import vn.smartfinance.domain.ai.AiSettingsRepository
import vn.smartfinance.domain.repository.ProfileRepository
import vn.smartfinance.ui.components.toMessage
import javax.inject.Inject
import javax.net.ssl.SSLException

sealed interface TestStatus {
    data object Idle : TestStatus
    data object Running : TestStatus
    data object Ready : TestStatus
    data class Failed(val message: String) : TestStatus
}

/** Bản nháp ô nhập của một provider (key không bao giờ được đọc ngược ra giao diện). */
data class ProviderDraft(val apiKey: String = "", val baseUrl: String = "", val fastModel: String = "", val smartModel: String = "")

data class AiSettingsUiState(
    val settings: AiSettings = AiSettings(),
    val drafts: Map<AiProviderId, ProviderDraft> = emptyMap(),
    val tests: Map<AiProviderId, TestStatus> = emptyMap(),
    val message: String? = null,
)

@HiltViewModel
class AiSettingsViewModel @Inject constructor(
    profiles: ProfileRepository,
    private val repository: AiSettingsRepository,
    private val orchestrator: AiOrchestrator,
) : ViewModel() {
    private val _state = MutableStateFlow(AiSettingsUiState())
    val state: StateFlow<AiSettingsUiState> = _state.asStateFlow()
    private var profileId: Long? = null
    private val errors = CoroutineExceptionHandler { _, _ -> _state.update { it.copy(message = "Đã xảy ra lỗi không mong muốn") } }

    init {
        viewModelScope.launch(errors) {
            profiles.observeActiveProfileId().filterNotNull().distinctUntilChanged().collectLatest { id ->
                profileId = id
                repository.observe(id).collect { settings ->
                    _state.update { s -> s.copy(settings = settings, drafts = CLOUD.associateWith { s.drafts[it] ?: draftOf(settings, it) }) }
                }
            }
        }
    }

    fun setMode(mode: AiMode) = launchWithProfile { repository.setMode(it, mode) }

    fun editDraft(provider: AiProviderId, transform: (ProviderDraft) -> ProviderDraft) =
        _state.update { it.copy(drafts = it.drafts + (provider to transform(it.drafts[provider] ?: ProviderDraft()))) }

    fun saveKey(provider: AiProviderId) = launchWithProfile { id ->
        val key = _state.value.drafts[provider]?.apiKey.orEmpty()
        report(repository.saveApiKey(id, provider, key), "Đã lưu API Key (mã hoá trên máy)")
        editDraft(provider) { it.copy(apiKey = "") }
        test(provider)
    }

    fun clearKey(provider: AiProviderId) = launchWithProfile { id ->
        report(repository.clearApiKey(id, provider), "Đã xoá API Key")
        setTest(provider, TestStatus.Idle)
    }

    fun saveAdvanced(provider: AiProviderId) = launchWithProfile { id ->
        val draft = _state.value.drafts[provider] ?: return@launchWithProfile
        val defaults = AiSettings.defaultsOf(provider) ?: return@launchWithProfile
        val settings = AiProviderSettings(
            baseUrl = draft.baseUrl.trim().takeIf(String::isNotEmpty),
            fastModel = draft.fastModel.trim().ifEmpty { defaults.fastModel },
            smartModel = draft.smartModel.trim().ifEmpty { defaults.smartModel },
        )
        report(repository.saveProvider(id, provider, settings), "Đã lưu cấu hình nâng cao")
    }

    /** Gửi 1 request nhẹ (đọc thông tin model) với key đã lưu. */
    fun test(provider: AiProviderId) = launchWithProfile { id ->
        val config = _state.value.settings.of(provider) ?: return@launchWithProfile
        val key = repository.apiKey(id, provider)
        if (key.isNullOrBlank()) return@launchWithProfile setTest(provider, TestStatus.Failed("Chưa có API Key"))
        setTest(provider, TestStatus.Running)
        val status = when (val r = orchestrator.testConnection(provider, AiEndpoint(key, config))) {
            is AppResult.Success -> TestStatus.Ready
            is AppResult.Failure -> TestStatus.Failed(r.error.testMessage())
        }
        setTest(provider, status)
    }

    fun consumeMessage() = _state.update { it.copy(message = null) }

    private fun setTest(provider: AiProviderId, status: TestStatus) = _state.update { it.copy(tests = it.tests + (provider to status)) }

    private fun report(result: AppResult<Unit>, success: String) =
        _state.update { it.copy(message = if (result is AppResult.Failure) result.error.toMessage() else success) }

    private fun launchWithProfile(block: suspend (Long) -> Unit) {
        val id = profileId ?: return
        viewModelScope.launch(errors) { block(id) }
    }

    private fun draftOf(settings: AiSettings, provider: AiProviderId): ProviderDraft {
        val config = settings.of(provider) ?: return ProviderDraft()
        return ProviderDraft(baseUrl = config.baseUrl.orEmpty(), fastModel = config.fastModel, smartModel = config.smartModel)
    }

    companion object {
        val CLOUD = listOf(AiProviderId.GEMINI, AiProviderId.CLAUDE)

        fun AppError.testMessage(): String = when {
            this is AppError.Network && (code == 401 || code == 403 || code == 400) -> "API Key không hợp lệ hoặc chưa được cấp quyền"
            this is AppError.Network && code == 404 -> "Không tìm thấy model — kiểm tra tên model trong mục Nâng cao"
            this is AppError.Network && code == 429 -> "Đã hết hạn mức gọi (429) — thử lại sau, app sẽ tạm dùng Offline"
            this is AppError.Network && code != null -> "Máy chủ AI báo lỗi (mã $code)"
            this is AppError.Network && cause is SSLException ->
                "Không tạo được kết nối bảo mật (SSL) — mạng/proxy/phần mềm diệt virus đang chặn HTTPS, hoặc giờ máy sai"
            this is AppError.Network -> "Không kết nối được — kiểm tra mạng hoặc Base URL"
            this is AppError.Validation -> reason
            else -> "Kiểm tra thất bại"
        }
    }
}
