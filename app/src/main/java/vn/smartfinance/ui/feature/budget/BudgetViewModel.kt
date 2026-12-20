package vn.smartfinance.ui.feature.budget

import vn.smartfinance.domain.usecase.ObserveVisibleProfileUseCase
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
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.finance.BudgetOverview
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.repository.BudgetRepository
import vn.smartfinance.domain.repository.CategoryRepository
import vn.smartfinance.domain.repository.ProfileRepository
import vn.smartfinance.domain.usecase.ObserveBudgetOverviewUseCase
import vn.smartfinance.domain.usecase.SetBudgetUseCase
import vn.smartfinance.ui.components.appZone
import vn.smartfinance.ui.components.toMessage
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

/** Ô sửa hạn mức đang mở: [categoryId] null = ngân sách tổng; [budgetId] null = đặt mới. */
data class BudgetEditor(val categoryId: Long?, val budgetId: Long?, val amountText: String)

data class BudgetUiState(
    val month: YearMonth = YearMonth.now(appZone),
    val overview: BudgetOverview? = null,
    val categories: List<Category> = emptyList(),
    val editor: BudgetEditor? = null,
    val message: String? = null,
)

@HiltViewModel
class BudgetViewModel @Inject constructor(
    private val visibleProfile: ObserveVisibleProfileUseCase,
    private val profiles: ProfileRepository,
    categories: CategoryRepository,
    private val observeOverview: ObserveBudgetOverviewUseCase,
    private val setBudget: SetBudgetUseCase,
    private val budgets: BudgetRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(BudgetUiState())
    val state: StateFlow<BudgetUiState> = _state.asStateFlow()
    private val month = MutableStateFlow(YearMonth.now(appZone))
    private var profileId: Long? = null
    private val errors = CoroutineExceptionHandler { _, _ -> _state.update { it.copy(message = "Không đọc được dữ liệu ngân sách") } }

    init {
        viewModelScope.launch(errors) {
            val profile = visibleProfile()
            combine(profile, month) { id, m -> id to m }.collectLatest { (id, m) ->
                profileId = id
                _state.update { it.copy(month = m) }
                combine(observeOverview(id, m, LocalDate.now(appZone), appZone), categories.observeCategories(id)) { o, c -> o to c }
                    .collect { (o, c) -> _state.update { it.copy(overview = o, categories = c) } }
            }
        }
    }

    fun shiftMonth(delta: Long) = month.update { it.plusMonths(delta) }

    fun openEditor(categoryId: Long?, budgetId: Long?, limit: Long?) =
        _state.update { it.copy(editor = BudgetEditor(categoryId, budgetId, limit?.toString().orEmpty())) }

    fun editEditor(transform: (BudgetEditor) -> BudgetEditor) = _state.update { s -> s.copy(editor = s.editor?.let(transform)) }

    fun closeEditor() = _state.update { it.copy(editor = null) }

    fun saveEditor(limit: Long?) {
        val editor = _state.value.editor ?: return
        val id = profileId ?: return
        if (limit == null) return _state.update { it.copy(message = "Số tiền không hợp lệ") }
        viewModelScope.launch(errors) {
            when (val r = setBudget(id, editor.categoryId, limit)) {
                is AppResult.Success -> _state.update { it.copy(editor = null, message = "Đã lưu ngân sách") }
                is AppResult.Failure -> _state.update { it.copy(message = r.error.toMessage()) }
            }
        }
    }

    fun deleteEditorBudget() {
        val budgetId = _state.value.editor?.budgetId ?: return
        val id = profileId ?: return
        viewModelScope.launch(errors) {
            val r = budgets.delete(id, budgetId)
            _state.update { it.copy(editor = null, message = if (r is AppResult.Failure) r.error.toMessage() else "Đã xoá ngân sách") }
        }
    }

    fun consumeMessage() = _state.update { it.copy(message = null) }
}
