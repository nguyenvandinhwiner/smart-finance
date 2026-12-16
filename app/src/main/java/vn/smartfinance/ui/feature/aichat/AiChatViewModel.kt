package vn.smartfinance.ui.feature.aichat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import vn.smartfinance.domain.ai.AiProviderId
import vn.smartfinance.domain.ai.chat.FinanceQueryEngine
import vn.smartfinance.domain.repository.ProfileRepository
import vn.smartfinance.domain.usecase.AnswerFinanceQuestionUseCase
import vn.smartfinance.ui.components.appZone
import javax.inject.Inject

/** Một tin nhắn; [provider] = null với tin của người dùng. Lịch sử chỉ nằm trong bộ nhớ (không lưu DB). */
data class ChatMessage(val id: Long, val text: String, val provider: AiProviderId?, val facts: List<String> = emptyList()) {
    val fromUser: Boolean get() = provider == null
}

data class AiChatUiState(
    val messages: List<ChatMessage> = listOf(ChatMessage(0, FinanceQueryEngine.HELP, AiProviderId.LOCAL_HEURISTIC)),
    val input: String = "",
    val busy: Boolean = false,
)

@HiltViewModel
class AiChatViewModel @Inject constructor(
    private val profiles: ProfileRepository,
    private val answer: AnswerFinanceQuestionUseCase,
) : ViewModel() {
    private val _state = MutableStateFlow(AiChatUiState())
    val state: StateFlow<AiChatUiState> = _state.asStateFlow()
    private var nextId = 1L
    private val errors = CoroutineExceptionHandler { _, _ ->
        _state.update { it.copy(busy = false, messages = it.messages + reply("Đã xảy ra lỗi, vui lòng thử lại.")) }
    }

    fun setInput(text: String) = _state.update { it.copy(input = text.take(MAX_INPUT)) }

    fun ask(question: String = _state.value.input) {
        val q = question.trim()
        if (q.isEmpty() || _state.value.busy) return
        _state.update { it.copy(input = "", busy = true, messages = it.messages + ChatMessage(nextId++, q, null)) }
        viewModelScope.launch(errors) {
            val profileId = profiles.observeActiveProfileId().filterNotNull().distinctUntilChanged().first()
            val r = answer(profileId, q, appZone)
            _state.update { it.copy(busy = false, messages = it.messages + ChatMessage(nextId++, r.text, r.provider, r.facts)) }
        }
    }

    private fun reply(text: String) = ChatMessage(nextId++, text, AiProviderId.LOCAL_HEURISTIC)

    private companion object {
        const val MAX_INPUT = 300
    }
}
