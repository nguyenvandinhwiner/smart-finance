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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import vn.smartfinance.domain.finance.BudgetOverview
import vn.smartfinance.domain.finance.HomeDashboard
import vn.smartfinance.domain.finance.MonthReportCalculator
import vn.smartfinance.domain.finance.NetWorthChange
import vn.smartfinance.domain.finance.SpendingSlice
import vn.smartfinance.domain.finance.SavingMaturity
import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.Transaction
import vn.smartfinance.domain.repository.AccountRepository
import vn.smartfinance.domain.repository.AppearanceRepository
import vn.smartfinance.domain.repository.CategoryRepository
import vn.smartfinance.domain.repository.ProfileRepository
import vn.smartfinance.domain.repository.TransactionRepository
import vn.smartfinance.domain.usecase.ObservePortfolioUseCase
import vn.smartfinance.domain.usecase.ObserveBudgetOverviewUseCase
import vn.smartfinance.ui.components.SliceDetail
import vn.smartfinance.ui.components.appZone
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import javax.inject.Inject

data class HomeDashboardState(
    val profileName: String = "",
    val greeting: String = "",
    val darkTheme: Boolean = true,
    val month: YearMonth = YearMonth.now(appZone),
    val change: NetWorthChange? = null,
    /** Tổng tài sản gồm cả đầu tư theo giá hiện tại; [invested] là phần đầu tư. */
    val totalAssets: Long = 0,
    val invested: Long = 0,
    val monthExpense: Long = 0,
    val slices: List<SpendingSlice> = emptyList(),
    val budget: BudgetOverview? = null,
    /** Tên các sổ tiết kiệm đã đáo hạn — thẻ nhắc tất toán/gửi tiếp. */
    val maturedSavings: List<String> = emptyList(),
)

/** Phần đầu tab Tổng quan theo mẫu `giao dien/`: lời chào, % tài sản tháng này, chi tiêu tháng, ngân sách. */
@HiltViewModel
class HomeDashboardViewModel @Inject constructor(
    private val visibleProfile: ObserveVisibleProfileUseCase,
    private val profiles: ProfileRepository,
    private val transactions: TransactionRepository,
    private val accounts: AccountRepository,
    private val categories: CategoryRepository,
    private val appearance: AppearanceRepository,
    private val portfolio: ObservePortfolioUseCase,
    private val budgetOverview: ObserveBudgetOverviewUseCase,
) : ViewModel() {

    private val _state = MutableStateFlow(HomeDashboardState(greeting = HomeDashboard.greeting(LocalTime.now(appZone).hour)))
    val state: StateFlow<HomeDashboardState> = _state.asStateFlow()
    private val _detail = MutableStateFlow<SliceDetail?>(null)
    /** Lát biểu đồ chi tiêu tháng đang mở xem danh sách giao dịch. */
    val detail: StateFlow<SliceDetail?> = _detail.asStateFlow()

    /** Dữ liệu tháng gần nhất đã vẽ biểu đồ, để lọc giao dịch khi chạm lát. */
    private data class MonthData(val transactions: List<Transaction>, val categories: List<Category>, val accounts: List<Account>)
    @Volatile private var monthData: MonthData? = null

    /** Lỗi đọc dữ liệu chỉ làm trống các thẻ, không làm hỏng danh sách giao dịch bên dưới. */
    private val errors = CoroutineExceptionHandler { _, _ -> }

    init {
        viewModelScope.launch(errors) { appearance.observeDarkTheme().collect { dark -> _state.update { it.copy(darkTheme = dark) } } }
        viewModelScope.launch(errors) {
            visibleProfile().collectLatest { id -> observe(id) }
        }
    }

    fun openSlice(slice: SpendingSlice) {
        val data = monthData ?: return
        val s = _state.value
        val txs = HomeDashboard.sliceTransactions(data.transactions, data.categories, slice, s.slices)
        _detail.value = SliceDetail(
            slice.category?.name ?: "Khác", "Tháng ${s.month.monthValue}/${s.month.year}", slice.amount, txs,
            data.categories.associateBy { it.id }, data.accounts.associateBy { it.id },
        )
    }

    fun closeDetail() {
        _detail.value = null
    }

    fun toggleTheme() {
        val dark = !_state.value.darkTheme
        viewModelScope.launch(errors) { appearance.setDarkTheme(dark) }
    }

    private suspend fun observe(profileId: Long) = coroutineScope {
        val month = YearMonth.now(appZone)
        val today = LocalDate.now(appZone)
        val from = month.atDay(1).atStartOfDay(appZone).toInstant().toEpochMilli()
        val to = month.plusMonths(1).atDay(1).atStartOfDay(appZone).toInstant().toEpochMilli()
        launch {
            profiles.observeProfiles().collect { list ->
                _state.update { it.copy(profileName = list.firstOrNull { p -> p.id == profileId }?.name.orEmpty()) }
            }
        }
        launch {
            combine(
                portfolio(profileId, appZone),
                transactions.observeTransactions(profileId, from, to),
                categories.observeCategories(profileId, includeHidden = true),
                accounts.observeAccounts(profileId),
            ) { summary, monthTx, cats, accountList ->
                val report = MonthReportCalculator.build(monthTx, cats, month, today, appZone)
                monthData = MonthData(monthTx, cats, accountList)
                _state.update {
                    it.copy(
                        month = month,
                        change = HomeDashboard.monthChange(
                            summary.totalAssets, monthTx, cats, accountList,
                            HomeDashboard.monthInvestmentDelta(summary, monthTx, cats, today, appZone),
                        ),
                        totalAssets = summary.totalAssets,
                        invested = summary.invested,
                        monthExpense = report.expense,
                        slices = HomeDashboard.spendingSlices(report.expenseByCategory),
                        maturedSavings = SavingMaturity.matured(accountList, System.currentTimeMillis()).map { a -> a.name },
                    )
                }
            }.collect {}
        }
        launch { budgetOverview(profileId, month, today, appZone).collect { o -> _state.update { it.copy(budget = o) } } }
    }
}
