package vn.smartfinance.ui.feature.report

import vn.smartfinance.domain.usecase.ObserveVisibleProfileUseCase
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vn.smartfinance.domain.finance.DateRange
import vn.smartfinance.domain.finance.ExpenseBreakdown
import vn.smartfinance.domain.finance.GroupShare
import vn.smartfinance.domain.finance.MilestoneBreakdown
import vn.smartfinance.domain.finance.IncomeExpenseStats
import vn.smartfinance.domain.finance.MonthExtreme
import vn.smartfinance.domain.finance.PeriodTotals
import vn.smartfinance.domain.finance.SourceShare
import vn.smartfinance.domain.finance.StatsPeriod
import vn.smartfinance.domain.repository.ProfileRepository
import vn.smartfinance.domain.usecase.CalculateNetWorthUseCase
import vn.smartfinance.domain.usecase.ObserveReportSourceUseCase
import vn.smartfinance.domain.usecase.ReportSource
import vn.smartfinance.ui.components.SliceDetail
import vn.smartfinance.ui.components.appZone
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

data class StatsSelection(val period: StatsPeriod = StatsPeriod.THIS_YEAR, val custom: DateRange? = null)

data class StatsUiState(
    val selection: StatsSelection = StatsSelection(),
    val range: DateRange? = null,
    val rows: List<PeriodTotals> = emptyList(),
    val totals: PeriodTotals? = null,
    val highestIncome: MonthExtreme? = null,
    val highestExpense: MonthExtreme? = null,
    val sources: List<SourceShare> = emptyList(),
    val receivables: Long = 0,
    /** Cơ cấu chi (biểu đồ tròn) của khoảng đang chọn, kèm số của kỳ trước để so sánh. */
    val expenseShares: List<GroupShare> = emptyList(),
    /** Biểu đồ tròn nhỏ của các mốc: tháng này, tháng trước, quý, năm nay, năm trước. */
    val milestones: List<MilestoneBreakdown> = emptyList(),
    /** Cơ cấu thu nhập theo nhóm cha của khoảng đang chọn, kèm số của kỳ trước. */
    val incomeShares: List<GroupShare> = emptyList(),
    /** Biểu đồ tròn nhỏ thu nhập qua các mốc (cùng các mốc với chi tiêu). */
    val incomeMilestones: List<MilestoneBreakdown> = emptyList(),
)

/** Màn "Thống Kê Thu - Chi" (mở từ tab Báo cáo). */
@HiltViewModel
class StatsViewModel @Inject constructor(
    private val visibleProfile: ObserveVisibleProfileUseCase,
    profiles: ProfileRepository,
    reportSource: ObserveReportSourceUseCase,
    netWorth: CalculateNetWorthUseCase,
) : ViewModel() {
    private val selection = MutableStateFlow(StatsSelection())
    private val _state = MutableStateFlow(StatsUiState())
    val state: StateFlow<StatsUiState> = _state.asStateFlow()
    private val _detail = MutableStateFlow<SliceDetail?>(null)
    /** Lát biểu đồ tròn đang mở xem danh sách giao dịch. */
    val detail: StateFlow<SliceDetail?> = _detail.asStateFlow()
    @Volatile private var source: ReportSource? = null
    private val errors = CoroutineExceptionHandler { _, _ -> }

    init {
        viewModelScope.launch(errors) {
            visibleProfile().collectLatest { id ->
                combine(reportSource(id), netWorth(id), selection) { source, worth, sel ->
                    this@StatsViewModel.source = source
                    val today = LocalDate.now(appZone)
                    val txs = source.transactions
                    val cats = source.categories
                    val first = txs.minOfOrNull { it.timestamp }?.let { Instant.ofEpochMilli(it).atZone(appZone).toLocalDate() }
                    val range = IncomeExpenseStats.range(sel.period, today, first, sel.custom)
                    val previous = ExpenseBreakdown.previousRange(sel.period, range)
                    StatsUiState(
                        selection = sel,
                        range = range,
                        rows = IncomeExpenseStats.summary(txs, cats, today, appZone),
                        totals = IncomeExpenseStats.totals("", txs, cats, range, appZone),
                        highestIncome = IncomeExpenseStats.highestIncomeMonth(txs, cats, range, appZone),
                        highestExpense = IncomeExpenseStats.highestExpenseMonth(txs, cats, range, appZone),
                        sources = IncomeExpenseStats.incomeSources(txs, cats, range, appZone),
                        receivables = worth.receivables,
                        expenseShares = ExpenseBreakdown.of(txs, cats, range, appZone, previous),
                        milestones = ExpenseBreakdown.milestones(txs, cats, today, appZone),
                        incomeShares = ExpenseBreakdown.of(txs, cats, range, appZone, previous, income = true),
                        incomeMilestones = ExpenseBreakdown.milestones(txs, cats, today, appZone, income = true),
                    )
                }.flowOn(Dispatchers.Default).collect { s -> _state.value = s }
            }
        }
    }

    /**
     * Mở giao dịch của lát [share]: của biểu đồ chính, hoặc của [milestone] khi chạm biểu đồ nhỏ; [period] = nhãn khoảng;
     * [income] = lát thuộc biểu đồ thu nhập.
     */
    fun openShare(share: GroupShare, period: String, milestone: MilestoneBreakdown? = null, income: Boolean = false) {
        val src = source ?: return
        val range = milestone?.range ?: _state.value.range ?: return
        val shares = milestone?.shares ?: _state.value.let { if (income) it.incomeShares else it.expenseShares }
        viewModelScope.launch(errors) {
            val txs = withContext(Dispatchers.Default) {
                ExpenseBreakdown.transactionsOf(src.transactions, src.categories, range, appZone, share, shares, income)
            }
            _detail.value = SliceDetail(
                share.name, milestone?.label ?: period, share.amount, txs,
                src.categories.associateBy { it.id }, src.accounts.associateBy { it.id }, if (income) "+" else "−",
            )
        }
    }

    fun closeDetail() {
        _detail.value = null
    }

    fun select(period: StatsPeriod) = selection.update { it.copy(period = period) }

    /** Khoảng tự chọn [from, to] (gồm cả ngày cuối); đảo lại nếu chọn ngược. */
    fun setCustom(from: LocalDate, to: LocalDate) {
        val (a, b) = if (from <= to) from to to else to to from
        selection.update { StatsSelection(StatsPeriod.CUSTOM, DateRange(a, b.plusDays(1))) }
    }
}
