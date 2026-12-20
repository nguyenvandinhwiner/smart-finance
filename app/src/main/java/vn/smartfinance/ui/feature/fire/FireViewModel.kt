package vn.smartfinance.ui.feature.fire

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
import vn.smartfinance.domain.finance.FireBaseline
import vn.smartfinance.domain.finance.FireCalculator
import vn.smartfinance.domain.finance.FirePlan
import vn.smartfinance.domain.finance.FireScenario
import vn.smartfinance.domain.finance.FireTarget
import vn.smartfinance.domain.finance.PortfolioSummary
import vn.smartfinance.domain.repository.ProfileRepository
import vn.smartfinance.domain.usecase.ObservePortfolioUseCase
import vn.smartfinance.domain.usecase.ObserveReportSourceUseCase
import vn.smartfinance.ui.components.appZone
import java.time.YearMonth
import javax.inject.Inject

/** Giả định "Kỳ vọng": [contribution] null = dùng số tiết kiệm thực tế mỗi tháng. */
data class FireParams(
    val contribution: Long? = null,
    val returnBps: Int = DEFAULT_RETURN_BPS,
    val applied: FireScenario = FireScenario.EXPECTED,
) {
    companion object {
        const val DEFAULT_RETURN_BPS = 800
    }
}

/** Kết quả một kịch bản; [standard]/[lean] = mốc rút 4% / 5% mỗi năm. */
data class ScenarioResult(val scenario: FireScenario, val contribution: Long, val returnBps: Int, val plan: FirePlan) {
    val standard: FireTarget get() = plan.targets.first { it.withdrawalRateBps == FireCalculator.STANDARD_BPS }
    val lean: FireTarget get() = plan.targets.first { it.withdrawalRateBps == FireCalculator.LEAN_BPS }
}

data class FireUiState(
    val baseline: FireBaseline? = null,
    val summary: PortfolioSummary? = null,
    val params: FireParams = FireParams(),
    val scenarios: List<ScenarioResult> = emptyList(),
) {
    val capital: Long get() = summary?.total ?: 0
    /** Vốn góp "Kỳ vọng" (thanh trượt). */
    val contribution: Long get() = params.contribution ?: baseline?.monthlySaving ?: 0
    val applied: ScenarioResult? get() = scenarios.firstOrNull { it.scenario == params.applied }
}

@HiltViewModel
class FireViewModel @Inject constructor(
    private val visibleProfile: ObserveVisibleProfileUseCase,
    profiles: ProfileRepository,
    reportSource: ObserveReportSourceUseCase,
    portfolio: ObservePortfolioUseCase,
) : ViewModel() {
    private val _state = MutableStateFlow(FireUiState())
    val state: StateFlow<FireUiState> = _state.asStateFlow()
    private val params = MutableStateFlow(FireParams())

    init {
        viewModelScope.launch(CoroutineExceptionHandler { _, _ -> }) {
            visibleProfile().collectLatest { id ->
                val inputs = combine(reportSource(id), portfolio(id, appZone)) { source, summary ->
                    FireCalculator.baseline(source.transactions, source.categories, YearMonth.now(appZone), appZone) to summary
                }
                combine(inputs, params) { (baseline, summary), p -> compute(baseline, summary, p) }
                    .flowOn(Dispatchers.Default)
                    .collect { s -> _state.value = s }
            }
        }
    }

    fun setContribution(value: Long) = params.update { it.copy(contribution = value.coerceAtLeast(0)) }

    fun setReturn(bps: Int) = params.update { it.copy(returnBps = bps.coerceIn(0, MAX_RETURN_BPS)) }

    fun apply(scenario: FireScenario) = params.update { it.copy(applied = scenario) }

    private fun compute(baseline: FireBaseline, summary: PortfolioSummary, p: FireParams): FireUiState {
        val state = FireUiState(baseline, summary, p)
        val annualExpense = baseline.avgMonthlyExpense * MONTHS
        val scenarios = FireScenario.entries.map { s ->
            val contribution = s.contribution(state.contribution)
            val returnBps = s.returnBps(p.returnBps)
            ScenarioResult(s, contribution, returnBps, FireCalculator.plan(annualExpense, state.capital.coerceAtLeast(0), contribution, returnBps))
        }
        return state.copy(scenarios = scenarios)
    }

    companion object {
        const val MAX_RETURN_BPS = 1_500
        private const val MONTHS = 12
    }
}
