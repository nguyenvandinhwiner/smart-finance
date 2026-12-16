package vn.smartfinance.ui.feature.wallet

import androidx.lifecycle.SavedStateHandle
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
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.domain.repository.AccountRepository
import vn.smartfinance.domain.repository.ProfileRepository
import vn.smartfinance.domain.repository.TransactionRepository
import vn.smartfinance.ui.components.toMessage
import javax.inject.Inject

data class AccountItem(val account: Account, val balance: Long)

data class AccountsUiState(
    val type: AccountType = AccountType.WALLET,
    val items: List<AccountItem> = emptyList(),
    val message: String? = null,
) {
    val total: Long get() = items.filterNot { it.account.archived }.sumOf { it.balance }
}

/** Thêm tài khoản mới; lãi suất nhập theo %/năm, lưu theo basis point. */
data class NewAccountInput(val name: String, val initialBalance: String, val ratePercent: String, val termMonths: String)

/** Danh sách Ví thanh toán hoặc Tiết Kiệm (tham số điều hướng `type`). */
@HiltViewModel
class AccountsViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val profiles: ProfileRepository,
    private val accounts: AccountRepository,
    private val transactions: TransactionRepository,
) : ViewModel() {

    private val type = savedState.get<String>(ARG_TYPE)
        ?.let { runCatching { AccountType.valueOf(it) }.getOrNull() } ?: AccountType.WALLET
    private val _state = MutableStateFlow(AccountsUiState(type = type))
    val state: StateFlow<AccountsUiState> = _state.asStateFlow()
    private var profileId: Long? = null

    private val errors = CoroutineExceptionHandler { _, _ -> _state.update { it.copy(message = "Đã xảy ra lỗi không mong muốn") } }

    init {
        viewModelScope.launch(errors) {
            profiles.observeActiveProfileId().filterNotNull().distinctUntilChanged().collectLatest { id ->
                profileId = id
                combine(accounts.observeAccounts(id), transactions.observeAccountBalances(id)) { list, balances ->
                    val byId = balances.associate { it.accountId to it.balance }
                    list.filter { it.type == type }.map { AccountItem(it, byId[it.id] ?: it.initialBalance) }
                        .sortedWith(compareBy<AccountItem> { it.account.archived }.thenBy { it.account.sortOrder })
                }.collect { items -> _state.update { it.copy(items = items) } }
            }
        }
    }

    fun dismissMessage() = _state.update { it.copy(message = null) }

    fun add(input: NewAccountInput) {
        val id = profileId ?: return
        val name = input.name.trim()
        val initial = if (input.initialBalance.isBlank()) 0L else Money.parse(input.initialBalance)
        val rate = input.ratePercent.replace(',', '.').toDoubleOrNull()
        val error = when {
            name.isEmpty() -> "Hãy nhập tên"
            initial == null -> "Số dư đầu không hợp lệ"
            input.ratePercent.isNotBlank() && (rate == null || rate < 0 || rate > MAX_RATE) -> "Lãi suất không hợp lệ"
            else -> null
        }
        if (error != null) return _state.update { it.copy(message = error) }
        val account = Account(
            profileId = id, name = name, type = type, initialBalance = initial ?: 0,
            // Lãi suất là tỉ lệ (không phải tiền) nên được phép đọc qua Double rồi làm tròn về basis point.
            interestRateBps = rate?.let { Math.round(it * 100).toInt() },
            termMonths = input.termMonths.toIntOrNull()?.takeIf { it > 0 },
            sortOrder = _state.value.items.size,
        )
        viewModelScope.launch(errors) {
            val result = accounts.save(account)
            val message = if (result is AppResult.Failure) result.error.toMessage() else "Đã thêm \"$name\""
            _state.update { it.copy(message = message) }
        }
    }

    fun setArchived(item: AccountItem, archived: Boolean) {
        val id = profileId ?: return
        viewModelScope.launch(errors) { accounts.setArchived(id, item.account.id, archived) }
    }

    companion object {
        const val ARG_TYPE = "type"
        private const val MAX_RATE = 100.0
    }
}
