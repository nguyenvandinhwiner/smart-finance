package vn.smartfinance.ui.feature.home

import vn.smartfinance.domain.usecase.ObserveVisibleProfileUseCase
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
import vn.smartfinance.domain.finance.TransactionSort
import vn.smartfinance.domain.finance.WalletSelection
import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.model.AppFeature
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.Transaction
import vn.smartfinance.domain.repository.AccountRepository
import vn.smartfinance.domain.repository.AppearanceRepository
import vn.smartfinance.domain.repository.AttachmentRepository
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
    /** Sắp theo thời gian: gom theo ngày. */
    val days: List<DayGroup> = emptyList(),
    /** Sắp theo số tiền: danh sách phẳng. */
    val ranked: List<Transaction> = emptyList(),
    /** Ô Ví: các ví chọn được, ví đang chọn (null = tất cả) và số dư hiển thị. */
    val walletChoices: List<Account> = emptyList(),
    val selectedWallet: Account? = null,
    val walletAmount: Long = 0,
    /** Id giao dịch có ảnh đính kèm. */
    val withImages: Set<Long> = emptySet(),
    val error: String? = null,
) {
    val categoriesById: Map<Long, Category> get() = categories.associateBy { it.id }
    val isEmpty: Boolean get() = days.isEmpty() && ranked.isEmpty()
}

/**
 * Tab Ví & Tổng Quan. Khoảng thời gian lọc ở DB (index profileId+timestamp); các điều kiện còn lại lọc
 * trong bộ nhớ bằng [TransactionFilters] — gõ tìm kiếm không phải truy vấn lại DB.
 */
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val visibleProfile: ObserveVisibleProfileUseCase,
    private val profiles: ProfileRepository,
    private val transactions: TransactionRepository,
    private val accounts: AccountRepository,
    private val categories: CategoryRepository,
    private val features: FeatureConfigRepository,
    private val netWorth: CalculateNetWorthUseCase,
    private val attachments: AttachmentRepository,
    private val appearance: AppearanceRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    private val filter = MutableStateFlow(TransactionFilter())
    private val inPeriod = MutableStateFlow<List<Transaction>>(emptyList())
    private var profileId: Long? = null

    private val errors = CoroutineExceptionHandler { _, _ ->
        _state.update { it.copy(loading = false, error = "Không đọc được dữ liệu") }
    }

    init {
        viewModelScope.launch(errors) {
            visibleProfile().collectLatest { id -> observe(id) }
        }
    }

    fun setQuery(query: String) = filter.update { it.copy(query = query) }
    fun setPeriod(period: PeriodPreset) = filter.update { it.copy(period = period) }
    fun setSort(sort: TransactionSort) = filter.update { it.copy(sort = sort) }
    fun applyFilter(newFilter: TransactionFilter) = filter.update { newFilter.copy(query = it.query, period = it.period, sort = it.sort) }
    fun clearFilters() = filter.update { TransactionFilter(period = it.period, query = it.query, sort = it.sort) }

    /** null = hiện tổng mọi ví. Lưu theo hồ sơ để mở lại app vẫn giữ lựa chọn. */
    fun selectWallet(accountId: Long?) {
        val id = profileId ?: return
        viewModelScope.launch(errors) { appearance.setHomeWallet(id, accountId) }
    }

    private suspend fun observe(profileId: Long) = coroutineScope {
        this@HomeViewModel.profileId = profileId
        launch { observeWalletTile(profileId) }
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
        launch { attachments.observeTransactionIds(profileId).collect { ids -> _state.update { it.copy(withImages = ids) } } }
        launch {
            filter.map { it.period }.distinctUntilChanged().collectLatest { period ->
                val range = period.range(LocalDate.now(appZone), appZone)
                transactions.observeTransactions(profileId, range.first, range.last + 1).collect { inPeriod.value = it }
            }
        }
        launch {
            combine(inPeriod, filter, _state.map { it.categories }.distinctUntilChanged()) { list, f, cats ->
                val visible = TransactionFilters.apply(list, cats, f)
                val byTime = f.sort.byTime
                _state.update {
                    it.copy(
                        loading = false,
                        filter = f,
                        days = if (byTime) TransactionFilters.groupByDay(visible, appZone, f.sort == TransactionSort.NEWEST) else emptyList(),
                        ranked = if (byTime) emptyList() else TransactionFilters.sortByAmount(visible, f.sort == TransactionSort.AMOUNT_DESC),
                        events = TransactionFilters.distinctEvents(list),
                    )
                }
            }.collect {}
        }
    }

    /** Tổng các ví lấy từ Tài sản ròng (đã có trong state) để hai nơi luôn khớp số. */
    private suspend fun observeWalletTile(profileId: Long) {
        combine(
            transactions.observeAccountBalances(profileId),
            accounts.observeAccounts(profileId),
            appearance.observeHomeWallet(profileId),
            _state.map { it.netWorth.wallets }.distinctUntilChanged(),
        ) { balances, accountList, selectedId, allWallets ->
            val selected = WalletSelection.resolve(selectedId, accountList)
            _state.update {
                it.copy(
                    walletChoices = WalletSelection.choices(accountList),
                    selectedWallet = selected,
                    walletAmount = WalletSelection.amount(selected, balances, allWallets),
                )
            }
        }.collect {}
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
