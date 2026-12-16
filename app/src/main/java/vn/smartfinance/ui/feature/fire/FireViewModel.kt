package vn.smartfinance.ui.feature.fire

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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import vn.smartfinance.domain.finance.FireBaseline
import vn.smartfinance.domain.finance.FireCalculator
import vn.smartfinance.domain.finance.FirePlan
import vn.smartfinance.domain.repository.ProfileRepository
import vn.smartfinance.domain.usecase.ObservePortfolioUseCase
import vn.smartfinance.domain.usecase.ObserveReportSourceUseCase
import vn.smartfinance.ui.components.appZone
import java.time.YearMonth
import javax.inject.Inject

/** Thanh trượt: [contribution] null = dùng số tiết kiệm thực tế mỗi tháng. */
data class FireParams(val contribution: Long? = null, val returnBps: Int = DEFAULT_RETURN_BPS) {
    companion object {
        const val DEFAULT_RETURN_BPS = 800
    }
}

data class FireUiState(
    val baseline: FireBaseline? = null,
    val capital: Long = 0,
    val params: FireParams = FireParams(),
    val plan: FirePlan? = null,
) {
    val contribution: Long get() = params.contribution ?: baseline?.monthlySaving ?: 0
}

@HiltViewModel
class FireViewModel @Inject constructor(
    profiles: ProfileRepository,
    reportSource: ObserveReportSourceUseCase,
    portfolio: ObservePortfolioUseCase,
) : ViewModel() {
    private val _state = MutableStateFlow(FireUiState())
    val state: StateFlow<FireUiState> = _state.asStateFlow()
    private val params = MutableStateFlow(FireParams())

    init {
        viewModelScope.launch(CoroutineExceptionHandler { _, _ -> }) {
            profiles.observeActiveProfileId().filterNotNull().distinctUntilChanged().collectLatest { id ->
                val inputs = combine(reportSource(id), portfolio(id, appZone)) { source, summary ->
                    FireCalculator.baseline(source.transactions, source.categories, YearMonth.now(appZone), appZone) to summary.total
                }
                combine(inputs, params) { (baseline, capital), p -> compute(baseline, capital, p) }
                    .flowOn(Dispatchers.Default)
                    .collect { s -> _state.value = s }
            }
        }
    }

    fun setContribution(value: Long) = params.update { it.copy(contribution = value.coerceAtLeast(0)) }

    fun setReturn(bps: Int) = params.update { it.copy(returnBps = bps.coerceIn(0, MAX_RETURN_BPS)) }

    private fun compute(baseline: FireBaseline, capital: Long, p: FireParams): FireUiState {
        val state = FireUiState(baseline, capital, p)
        val plan = FireCalculator.plan(baseline.avgMonthlyExpense * MONTHS, capital.coerceAtLeast(0), state.contribution, p.returnBps)
        return state.copy(plan = plan)
    }

    companion object {
        const val MAX_RETURN_BPS = 1_500
        private const val MONTHS = 12
    }
}
