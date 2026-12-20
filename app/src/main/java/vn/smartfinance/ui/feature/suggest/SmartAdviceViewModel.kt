package vn.smartfinance.ui.feature.suggest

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
import vn.smartfinance.domain.finance.BudgetSuggestion
import vn.smartfinance.domain.finance.CategorySuggestion
import vn.smartfinance.domain.usecase.AdviceOutcome
import vn.smartfinance.domain.usecase.ApplyCategorySuggestionUseCase
import vn.smartfinance.domain.usecase.GenerateAdviceUseCase
import vn.smartfinance.domain.usecase.ObserveVisibleProfileUseCase
import vn.smartfinance.domain.usecase.SetBudgetUseCase
import vn.smartfinance.ui.components.appZone
import vn.smartfinance.ui.components.toMessage
import javax.inject.Inject

data class SmartAdviceUiState(
    val loading: Boolean = true,
    val outcome: AdviceOutcome? = null,
    /** Tên danh mục / id danh mục ngân sách đã áp dụng trong lần xem này. */
    val appliedCategories: Set<String> = emptySet(),
    val appliedBudgets: Set<Long> = emptySet(),
    val busy: Boolean = false,
    val message: String? = null,
)

/** Màn "Gợi ý thông minh" (D100): danh mục cha–con và ngân sách do AI đề xuất, người dùng chọn áp dụng. */
@HiltViewModel
class SmartAdviceViewModel @Inject constructor(
    private val visibleProfile: ObserveVisibleProfileUseCase,
    private val generate: GenerateAdviceUseCase,
    private val applyCategory: ApplyCategorySuggestionUseCase,
    private val setBudget: SetBudgetUseCase,
) : ViewModel() {
    private val _state = MutableStateFlow(SmartAdviceUiState())
    val state: StateFlow<SmartAdviceUiState> = _state.asStateFlow()
    private var profileId: Long? = null
    private val errors = CoroutineExceptionHandler { _, _ ->
        _state.update { it.copy(loading = false, busy = false, message = "Không tạo được gợi ý, thử lại sau") }
    }

    init {
        refresh()
    }

    fun refresh() {
        if (_state.value.busy) return
        _state.update { it.copy(loading = true, appliedCategories = emptySet(), appliedBudgets = emptySet()) }
        viewModelScope.launch(errors) {
            val id = profileId ?: visibleProfile().first().also { profileId = it }
            val outcome = generate(id, appZone)
            _state.update { it.copy(loading = false, outcome = outcome) }
        }
    }

    fun apply(suggestion: CategorySuggestion) = runBusy { id ->
        when (val r = applyCategory(id, suggestion)) {
            is AppResult.Success -> {
                val moved = if (r.data > 0) " và chuyển ${r.data} giao dịch" else ""
                _state.update { it.copy(appliedCategories = it.appliedCategories + suggestion.name, message = "Đã thêm \"${suggestion.name}\"$moved") }
            }
            is AppResult.Failure -> _state.update { it.copy(message = r.error.toMessage()) }
        }
    }

    fun apply(suggestion: BudgetSuggestion) = runBusy { id -> saveBudget(id, suggestion)?.let { msg -> _state.update { it.copy(message = msg) } } }

    fun applyAllBudgets() = runBusy { id ->
        val pending = _state.value.outcome?.result?.budgets.orEmpty().filter { it.categoryId !in _state.value.appliedBudgets }
        val error = pending.firstNotNullOfOrNull { saveBudget(id, it) }
        _state.update { it.copy(message = error ?: "Đã đặt ${pending.size} hạn mức ngân sách") }
    }

    fun consumeMessage() = _state.update { it.copy(message = null) }

    /** null = thành công. */
    private suspend fun saveBudget(id: Long, s: BudgetSuggestion): String? = when (val r = setBudget(id, s.categoryId, s.limit)) {
        is AppResult.Success -> {
            _state.update { it.copy(appliedBudgets = it.appliedBudgets + s.categoryId, message = "Đã đặt ngân sách ${s.name}") }
            null
        }
        is AppResult.Failure -> r.error.toMessage()
    }

    private fun runBusy(block: suspend (Long) -> Unit) {
        val id = profileId ?: return
        if (_state.value.busy) return
        _state.update { it.copy(busy = true) }
        viewModelScope.launch(errors) {
            block(id)
            _state.update { it.copy(busy = false) }
        }
    }
}
