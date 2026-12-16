package vn.smartfinance.ui.feature.invest

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.finance.PortfolioSummary
import vn.smartfinance.domain.model.AssetClass
import vn.smartfinance.domain.model.Investment
import vn.smartfinance.domain.repository.InvestmentRepository
import vn.smartfinance.domain.repository.ProfileRepository
import vn.smartfinance.domain.usecase.ObservePortfolioUseCase
import vn.smartfinance.domain.usecase.SaveInvestmentUseCase
import vn.smartfinance.ui.components.appZone
import vn.smartfinance.ui.components.toMessage
import javax.inject.Inject

data class InvestUiState(
    val summary: PortfolioSummary? = null,
    /** Hộp thêm/sửa đang mở: id = 0 ⇒ thêm mới. */
    val editing: Investment? = null,
    val message: String? = null,
)

@HiltViewModel
class InvestViewModel @Inject constructor(
    profiles: ProfileRepository,
    observePortfolio: ObservePortfolioUseCase,
    private val saveInvestment: SaveInvestmentUseCase,
    private val investments: InvestmentRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(InvestUiState())
    val state: StateFlow<InvestUiState> = _state.asStateFlow()
    private var profileId: Long? = null
    private val errors = CoroutineExceptionHandler { _, _ -> _state.update { it.copy(message = "Không đọc được danh mục đầu tư") } }

    init {
        viewModelScope.launch(errors) {
            profiles.observeActiveProfileId().filterNotNull().distinctUntilChanged().collectLatest { id ->
                profileId = id
                observePortfolio(id, appZone).collect { s -> _state.update { it.copy(summary = s) } }
            }
        }
    }

    fun add(assetClass: AssetClass) {
        val id = profileId ?: return
        val now = System.currentTimeMillis()
        _state.update { it.copy(editing = Investment(profileId = id, assetClass = assetClass, name = "", costBasis = 0, startAt = now, updatedAt = now)) }
    }

    fun edit(investment: Investment) = _state.update { it.copy(editing = investment) }

    fun closeEditor() = _state.update { it.copy(editing = null) }

    fun save(investment: Investment) {
        viewModelScope.launch(errors) {
            when (val r = saveInvestment(investment.copy(updatedAt = System.currentTimeMillis()))) {
                is AppResult.Success -> _state.update { it.copy(editing = null, message = "Đã lưu tài sản") }
                is AppResult.Failure -> _state.update { it.copy(message = r.error.toMessage()) }
            }
        }
    }

    fun delete(investment: Investment) {
        viewModelScope.launch(errors) {
            val r = investments.delete(investment.profileId, investment.id)
            _state.update { it.copy(editing = null, message = if (r is AppResult.Failure) r.error.toMessage() else "Đã xoá tài sản") }
        }
    }

    fun consumeMessage() = _state.update { it.copy(message = null) }
}
