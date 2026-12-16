package vn.smartfinance.ui.feature.home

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
import vn.smartfinance.domain.ai.AiProviderId
import vn.smartfinance.domain.ai.ResolvedEntry
import vn.smartfinance.domain.repository.ProfileRepository
import vn.smartfinance.domain.usecase.ParseQuickEntryUseCase
import vn.smartfinance.domain.usecase.SaveAiEntriesUseCase
import vn.smartfinance.ui.components.toMessage
import javax.inject.Inject

data class AiQuickEntryUiState(
    val text: String = "",
    val busy: Boolean = false,
    val entries: List<ResolvedEntry> = emptyList(),
    val provider: AiProviderId? = null,
    val message: String? = null,
) {
    val previewOpen: Boolean get() = entries.isNotEmpty()
}

/** Thanh nhập AI trên Tổng quan: câu tự nhiên/giọng nói → xem trước các khoản → "Lưu tất cả" 1 chạm. */
@HiltViewModel
class AiQuickEntryViewModel @Inject constructor(
    private val profiles: ProfileRepository,
    private val parse: ParseQuickEntryUseCase,
    private val saveAll: SaveAiEntriesUseCase,
) : ViewModel() {
    private val _state = MutableStateFlow(AiQuickEntryUiState())
    val state: StateFlow<AiQuickEntryUiState> = _state.asStateFlow()
    private val errors = CoroutineExceptionHandler { _, _ -> _state.update { it.copy(busy = false, message = "Không xử lý được câu nhập") } }

    fun setText(text: String) = _state.update { it.copy(text = text.take(ParseQuickEntryUseCase.MAX_LENGTH)) }

    /** Kết quả nhận dạng giọng nói được nối vào ô nhập rồi phân tích ngay. */
    fun onSpeech(spoken: String) {
        val current = _state.value.text.trim()
        setText(if (current.isEmpty()) spoken else "$current, $spoken")
        submit()
    }

    fun submit() {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true) }
        viewModelScope.launch(errors) {
            val profileId = profiles.observeActiveProfileId().first() ?: return@launch _state.update { it.copy(busy = false) }
            when (val r = parse(profileId, _state.value.text)) {
                is AppResult.Success -> _state.update { it.copy(busy = false, entries = r.data.entries, provider = r.data.provider) }
                is AppResult.Failure -> _state.update { it.copy(busy = false, message = r.error.toMessage()) }
            }
        }
    }

    fun remove(index: Int) = _state.update { it.copy(entries = it.entries.filterIndexed { i, _ -> i != index }) }

    fun dismissPreview() = _state.update { it.copy(entries = emptyList()) }

    fun saveAll() {
        if (_state.value.busy) return
        val entries = _state.value.entries
        _state.update { it.copy(busy = true) }
        viewModelScope.launch(errors) {
            val profileId = profiles.observeActiveProfileId().first() ?: return@launch _state.update { it.copy(busy = false) }
            when (val r = saveAll(profileId, entries)) {
                is AppResult.Success -> _state.update {
                    val skipped = r.data.skippedDuplicates.takeIf { n -> n > 0 }?.let { n -> ", bỏ qua $n khoản trùng trong 5 phút" }.orEmpty()
                    AiQuickEntryUiState(message = "Đã lưu ${r.data.saved} giao dịch$skipped")
                }
                is AppResult.Failure -> _state.update { it.copy(busy = false, message = r.error.toMessage()) }
            }
        }
    }

    fun consumeMessage() = _state.update { it.copy(message = null) }
}
