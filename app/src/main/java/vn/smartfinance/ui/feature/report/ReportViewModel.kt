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
import vn.smartfinance.domain.finance.CashflowReport
import vn.smartfinance.domain.finance.FlowPoint
import vn.smartfinance.domain.finance.FlowTimeline
import vn.smartfinance.domain.finance.MonthReport
import vn.smartfinance.domain.finance.MonthReportCalculator
import vn.smartfinance.domain.finance.NetWorthPoint
import vn.smartfinance.domain.finance.PortfolioSummary
import vn.smartfinance.domain.finance.ReportCalculator
import vn.smartfinance.domain.finance.ReportGranularity
import vn.smartfinance.domain.finance.SpendingHeatmap
import vn.smartfinance.domain.finance.TimelineScale
import vn.smartfinance.domain.finance.TrendCalculator
import vn.smartfinance.domain.finance.YearForecast
import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.Transaction
import vn.smartfinance.domain.repository.ProfileRepository
import vn.smartfinance.domain.usecase.ObservePortfolioUseCase
import vn.smartfinance.domain.usecase.ObserveReportSourceUseCase
import vn.smartfinance.domain.usecase.ReportSource
import vn.smartfinance.ui.components.appZone
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

enum class ReportMode { MONTH, YEAR }

/** Lựa chọn của người dùng trên tab Báo Cáo. */
data class ReportParams(
    val mode: ReportMode = ReportMode.MONTH,
    val year: Int = LocalDate.now(appZone).year,
    /** Tháng của báo cáo tháng và lịch chi tiêu. */
    val month: YearMonth = YearMonth.now(appZone),
    val selectedDay: LocalDate? = null,
    val cashGranularity: ReportGranularity = ReportGranularity.MONTH,
    val byParent: Boolean = true,
    val netWorthGranularity: ReportGranularity = ReportGranularity.MONTH,
    /** Biểu đồ Thu – Chi ở báo cáo tháng: mốc thời gian và kiểu vẽ (kiểu vẽ dùng chung cho báo cáo năm). */
    val timelineScale: TimelineScale = TimelineScale.MONTH,
    val chartStyle: ChartStyle = ChartStyle.BAR,
)

data class ReportUiState(
    val loading: Boolean = true,
    val params: ReportParams = ReportParams(),
    val forecast: YearForecast? = null,
    val monthReport: MonthReport? = null,
    val heatmap: SpendingHeatmap? = null,
    val timeline: List<FlowPoint> = emptyList(),
    val dayTransactions: List<Transaction> = emptyList(),
    val cashflow: CashflowReport? = null,
    val netWorth: List<NetWorthPoint> = emptyList(),
    val categories: Map<Long, Category> = emptyMap(),
    val accounts: Map<Long, Account> = emptyMap(),
    val error: String? = null,
)

/** Mọi phép tính chạy trên Dispatchers.Default; UI chỉ vẽ kết quả đã tính sẵn ⇒ cuộn không phải tính lại. */
@HiltViewModel
class ReportViewModel @Inject constructor(
    private val visibleProfile: ObserveVisibleProfileUseCase,
    private val profiles: ProfileRepository,
    private val observeSource: ObserveReportSourceUseCase,
    private val portfolio: ObservePortfolioUseCase,
) : ViewModel() {
    private val params = MutableStateFlow(ReportParams())
    private val _state = MutableStateFlow(ReportUiState())
    val state: StateFlow<ReportUiState> = _state.asStateFlow()
    private val errors = CoroutineExceptionHandler { _, _ -> _state.update { it.copy(loading = false, error = "Không tính được báo cáo") } }

    init {
        viewModelScope.launch(errors) {
            visibleProfile().collectLatest { id ->
                combine(observeSource(id), portfolio(id, appZone), params) { source, summary, p -> compute(source, summary, p) }
                    .flowOn(Dispatchers.Default)
                    .collect { computed -> _state.value = computed }
            }
        }
    }

    fun shiftYear(delta: Int) = params.update { it.copy(year = it.year + delta) }
    fun setMode(mode: ReportMode) = params.update { it.copy(mode = mode) }
    fun shiftMonth(delta: Long) = params.update { it.copy(month = it.month.plusMonths(delta), selectedDay = null) }
    fun selectDay(day: LocalDate) = params.update { it.copy(selectedDay = day.takeIf { d -> d != it.selectedDay }) }
    fun setCashGranularity(value: ReportGranularity) = params.update { it.copy(cashGranularity = value) }
    fun setByParent(value: Boolean) = params.update { it.copy(byParent = value) }
    fun setNetWorthGranularity(value: ReportGranularity) = params.update { it.copy(netWorthGranularity = value) }
    fun setTimelineScale(value: TimelineScale) = params.update { it.copy(timelineScale = value) }
    fun setChartStyle(value: ChartStyle) = params.update { it.copy(chartStyle = value) }

    private fun compute(source: ReportSource, summary: PortfolioSummary, p: ReportParams): ReportUiState {
        val today = LocalDate.now(appZone)
        val txs = source.transactions
        return ReportUiState(
            loading = false,
            params = p,
            forecast = ReportCalculator.yearForecast(txs, source.categories, p.year, today, appZone),
            monthReport = MonthReportCalculator.build(txs, source.categories, p.month, today, appZone),
            heatmap = ReportCalculator.heatmap(txs, source.categories, p.month, appZone),
            timeline = FlowTimeline.build(txs, source.categories, p.month, p.timelineScale, appZone),
            dayTransactions = p.selectedDay?.let { day -> txs.filter { it.localDate() == day }.sortedByDescending { it.timestamp } }.orEmpty(),
            cashflow = TrendCalculator.cashflow(txs, source.categories, p.cashGranularity, p.year, p.byParent, appZone),
            netWorth = TrendCalculator.netWorthHistory(
                source.netWorth, txs, source.categories, source.accounts, p.netWorthGranularity, today, appZone, summary.holdings, summary.monthEndValues,
            ),
            categories = source.categories.associateBy { it.id },
            accounts = source.accounts.associateBy { it.id },
        )
    }

    private fun Transaction.localDate(): LocalDate = Instant.ofEpochMilli(timestamp).atZone(appZone).toLocalDate()
}
