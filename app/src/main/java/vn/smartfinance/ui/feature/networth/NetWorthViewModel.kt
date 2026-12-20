package vn.smartfinance.ui.feature.networth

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
import vn.smartfinance.domain.finance.FinancialHealth
import vn.smartfinance.domain.finance.FireCalculator
import vn.smartfinance.domain.finance.HomeDashboard
import vn.smartfinance.domain.finance.NetWorthBreakdown
import vn.smartfinance.domain.finance.NetWorthChange
import vn.smartfinance.domain.finance.NetWorthLayers
import vn.smartfinance.domain.finance.PortfolioSummary
import vn.smartfinance.domain.finance.WalletHistory
import vn.smartfinance.domain.finance.WalletSeries
import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.repository.ProfileRepository
import vn.smartfinance.domain.usecase.ObservePortfolioUseCase
import vn.smartfinance.domain.usecase.ObserveReportSourceUseCase
import vn.smartfinance.ui.components.appZone
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

enum class NetWorthRange(val label: String, val months: Int?) { ONE_YEAR("1 năm", 12), THREE_YEARS("3 năm", 36), ALL("Tất cả", null) }

data class NetWorthUiState(
    val summary: PortfolioSummary? = null,
    val change: NetWorthChange? = null,
    val history: List<NetWorthLayers> = emptyList(),
    val health: FinancialHealth? = null,
    val range: NetWorthRange = NetWorthRange.THREE_YEARS,
    /** Ví/sổ tiết kiệm có thể chọn theo dõi trên biểu đồ. */
    val wallets: List<Account> = emptyList(),
    /** Rỗng = xem Tổng tài sản; có phần tử = xem số dư từng ví đã chọn. */
    val selectedWallets: Set<Long> = emptySet(),
    val walletSeries: List<WalletSeries> = emptyList(),
)

/** Màn "Biểu Đồ Tài Sản Ròng": tổng, lịch sử theo lớp, cơ cấu và chỉ số sức khoẻ tài chính. */
@HiltViewModel
class NetWorthViewModel @Inject constructor(
    private val visibleProfile: ObserveVisibleProfileUseCase,
    profiles: ProfileRepository,
    reportSource: ObserveReportSourceUseCase,
    portfolio: ObservePortfolioUseCase,
) : ViewModel() {
    private val range = MutableStateFlow(NetWorthRange.THREE_YEARS)
    private val selected = MutableStateFlow(emptySet<Long>())
    private val _state = MutableStateFlow(NetWorthUiState())
    val state: StateFlow<NetWorthUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch(CoroutineExceptionHandler { _, _ -> }) {
            visibleProfile().collectLatest { id ->
                combine(reportSource(id), portfolio(id, appZone), range, selected) { source, summary, r, picked ->
                    val today = LocalDate.now(appZone)
                    val month = YearMonth.from(today)
                    val monthTx = source.transactions.filter { YearMonth.from(Instant.ofEpochMilli(it.timestamp).atZone(appZone)) == month }
                    val expense = FireCalculator.baseline(source.transactions, source.categories, month, appZone).avgMonthlyExpense
                    val history = NetWorthBreakdown.history(
                        summary.base, source.transactions, source.categories, source.accounts, r.months, today, appZone, summary.holdings, summary.monthEndValues,
                    )
                    val investmentDelta = HomeDashboard.monthInvestmentDelta(summary, monthTx, source.categories, today, appZone)
                    val wallets = WalletHistory.selectable(source.accounts)
                    val chosen = wallets.filter { it.id in picked }
                    NetWorthUiState(
                        summary = summary,
                        change = HomeDashboard.monthChange(summary.total, monthTx, source.categories, source.accounts, investmentDelta),
                        history = history,
                        health = NetWorthBreakdown.health(summary, expense),
                        range = r,
                        wallets = wallets,
                        selectedWallets = chosen.map { it.id }.toSet(),
                        walletSeries = WalletHistory.series(chosen, source.transactions, history.map { it.end }, appZone),
                    )
                }.flowOn(Dispatchers.Default).collect { s -> _state.value = s }
            }
        }
    }

    fun setRange(value: NetWorthRange) = range.update { value }

    /** Chọn/bỏ một ví trên biểu đồ; bỏ hết thì quay về Tổng tài sản. */
    fun toggleWallet(accountId: Long) = selected.update { if (accountId in it) it - accountId else it + accountId }

    fun showTotal() = selected.update { emptySet() }
}
