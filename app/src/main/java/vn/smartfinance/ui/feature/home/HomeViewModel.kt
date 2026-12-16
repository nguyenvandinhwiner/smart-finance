package vn.smartfinance.ui.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import vn.smartfinance.domain.finance.DayGroup
import vn.smartfinance.domain.finance.DebtBookBuilder
import vn.smartfinance.domain.finance.DebtSummary
import vn.smartfinance.domain.finance.NetWorth
import vn.smartfinance.domain.finance.PeriodPreset
import vn.smartfinance.domain.finance.TransactionFilter
import vn.smartfinance.domain.finance.TransactionFilters
import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.model.AppFeature
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.Transaction
import vn.smartfinance.domain.repository.AccountRepository
import vn.smartfinance.domain.repository.CategoryRepository
import vn.smartfinance.domain.repository.FeatureConfigRepository
import vn.smartfinance.domain.repository.ProfileRepository
import vn.smartfinance.domain.repository.TransactionRepository
import vn.smartfinance.domain.usecase.CalculateNetWorthUseCase
import vn.smartfinance.ui.components.appZone
import java.time.LocalDate
import javax.inject.Inject

data class HomeUiState(
    val loading: Boolean = true,
    val netWorth: NetWorth = NetWorth(0, 0, 0, 0),
    val debt: DebtSummary = DebtSummary(0, 0),
    val debtEnabled: Boolean = true,
    val pendingCount: Int = 0,
    val accounts: Map<Long, Account> = emptyMap(),
    val categories: List<Category> = emptyList(),
    val events: List<String> = emptyList(),
    val filter: TransactionFilter = TransactionFilter(),
    val days: List<DayGroup> = emptyList(),
    val error: String? = null,
) {
    val categoriesById: Map<Long, Category> get() = categories.associateBy { it.id }
}

/**
 * Tab Ví & Tổng Quan. Khoảng thời gian lọc ở DB (index profileId+timestamp); các điều kiện còn lại lọc
 * trong bộ nhớ bằng [TransactionFilters] — gõ tìm kiếm không phải truy vấn lại DB.
 */
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val profiles: ProfileRepository,
    private val transactions: TransactionRepository,
    private val accounts: AccountRepository,
    private val categories: CategoryRepository,
    private val features: FeatureConfigRepository,
    private val netWorth: CalculateNetWorthUseCase,
) : ViewModel() {

    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    private val filter = MutableStateFlow(TransactionFilter())
    private val inPeriod = MutableStateFlow<List<Transaction>>(emptyList())

    private val errors = CoroutineExceptionHandler { _, _ ->
        _state.update { it.copy(loading = false, error = "Không đọc được dữ liệu") }
    }

    init {
        viewModelScope.launch(errors) {
            profiles.observeActiveProfileId().filterNotNull().distinctUntilChanged().collectLatest { id -> observe(id) }
        }
    }

    fun setQuery(query: String) = filter.update { it.copy(query = query) }
    fun setPeriod(period: PeriodPreset) = filter.update { it.copy(period = period) }
    fun applyFilter(newFilter: TransactionFilter) = filter.update { newFilter.copy(query = it.query, period = it.period) }
    fun clearFilters() = filter.update { TransactionFilter(period = it.period, query = it.query) }

    private suspend fun observe(profileId: Long) = coroutineScope {
        launch {
            combine(
                netWorth(profileId),
                accounts.observeAccounts(profileId),
                categories.observeCategories(profileId, includeHidden = true),
                features.observeFeatures(profileId),
                transactions.observePendingNotes(profileId),
            ) { worth, accountList, categoryList, flags, pending ->
                _state.update {
                    it.copy(
                        netWorth = worth,
                        accounts = accountList.associateBy(Account::id),
                        categories = categoryList,
                        debtEnabled = flags[AppFeature.DEBT_BOOK] ?: true,
                        pendingCount = pending.size,
                    )
                }
            }.collect {}
        }
        launch { observeDebtSummary(profileId) }
        launch {
            filter.map { it.period }.distinctUntilChanged().collectLatest { period ->
                val range = period.range(LocalDate.now(appZone), appZone)
                transactions.observeTransactions(profileId, range.first, range.last + 1).collect { inPeriod.value = it }
            }
        }
        launch {
            combine(inPeriod, filter, _state.map { it.categories }.distinctUntilChanged()) { list, f, cats ->
                val visible = TransactionFilters.apply(list, cats, f)
                _state.update {
                    it.copy(
                        loading = false,
                        filter = f,
                        days = TransactionFilters.groupByDay(visible, appZone),
                        events = TransactionFilters.distinctEvents(list),
                    )
                }
            }.collect {}
        }
    }

    /** Thẻ Sổ Nợ dùng cùng cách tính với màn Sổ Nợ chi tiết để hai nơi luôn khớp số. */
    private suspend fun observeDebtSummary(profileId: Long) {
        combine(
            transactions.observeDebtTransactions(profileId),
            categories.observeCategories(profileId, includeHidden = true),
            accounts.observeAccounts(profileId),
        ) { debtTx, cats, accountList ->
            val people = DebtBookBuilder.build(debtTx, cats.associateBy { it.id }, accountList.associate { it.id to it.type })
            _state.update { it.copy(debt = DebtBookBuilder.summarize(people)) }
        }.collect {}
    }
}
