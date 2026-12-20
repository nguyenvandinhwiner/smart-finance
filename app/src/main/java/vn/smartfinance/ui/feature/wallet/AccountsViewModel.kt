package vn.smartfinance.ui.feature.wallet

import vn.smartfinance.domain.usecase.ObserveVisibleProfileUseCase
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
import vn.smartfinance.domain.finance.SavingMaturity
import vn.smartfinance.domain.repository.AccountRepository
import vn.smartfinance.domain.repository.ProfileRepository
import vn.smartfinance.domain.repository.TransactionRepository
import vn.smartfinance.domain.usecase.AdjustBalanceUseCase
import vn.smartfinance.domain.usecase.DeleteAccountUseCase
import vn.smartfinance.domain.usecase.NewSaving
import vn.smartfinance.domain.usecase.RenameAccountUseCase
import vn.smartfinance.domain.usecase.SavingDepositUseCase
import vn.smartfinance.domain.usecase.SavingRenewal
import vn.smartfinance.domain.usecase.SavingSettlement
import vn.smartfinance.domain.usecase.SavingWithdrawal
import vn.smartfinance.domain.usecase.SavingTerms
import vn.smartfinance.domain.usecase.SettleSavingUseCase
import vn.smartfinance.domain.usecase.UpdateSavingTermsUseCase
import vn.smartfinance.domain.usecase.WithdrawSavingUseCase
import vn.smartfinance.ui.components.appZone
import vn.smartfinance.ui.components.toMessage
import javax.inject.Inject

data class AccountItem(val account: Account, val balance: Long)

data class AccountsUiState(
    val type: AccountType = AccountType.WALLET,
    val items: List<AccountItem> = emptyList(),
    /** Ví thanh toán còn dùng: nơi nhận tiền khi rút tiết kiệm. */
    val wallets: List<AccountItem> = emptyList(),
    val message: String? = null,
) {
    /** Tài khoản chưa lưu trữ — màn Tiết Kiệm chỉ hiện các sổ này (rút hết thì sổ tự lưu trữ). */
    val active: List<AccountItem> get() = items.filterNot { it.account.archived }

    val total: Long get() = items.filterNot { it.account.archived }.sumOf { it.balance }

    /** Sổ đã tới ngày đáo hạn, cần tất toán hoặc gửi tiếp với lãi suất/kỳ hạn mới. */
    fun matured(now: Long): List<AccountItem> = items.filter { SavingMaturity.isMatured(it.account, now) }
}

/** Thêm tài khoản mới; lãi suất nhập theo %/năm, lưu theo basis point. */
data class NewAccountInput(
    val name: String,
    val initialBalance: String,
    val ratePercent: String,
    val termMonths: String,
    /** Sổ tiết kiệm: ví bị trừ tiền gửi; null = số dư có sẵn (không trừ ví nào). */
    val fromWalletId: Long? = null,
    /** Sổ tiết kiệm: ngày gửi (epoch millis) — mốc tính ngày đáo hạn. */
    val depositAt: Long = System.currentTimeMillis(),
)

/** Danh sách Ví thanh toán hoặc Tiết Kiệm (tham số điều hướng `type`). */
@HiltViewModel
class AccountsViewModel @Inject constructor(
    private val visibleProfile: ObserveVisibleProfileUseCase,
    savedState: SavedStateHandle,
    private val profiles: ProfileRepository,
    private val accounts: AccountRepository,
    private val transactions: TransactionRepository,
    private val withdrawSaving: WithdrawSavingUseCase,
    private val adjustBalance: AdjustBalanceUseCase,
    private val renameAccount: RenameAccountUseCase,
    private val deleteAccount: DeleteAccountUseCase,
    private val savingDeposit: SavingDepositUseCase,
    private val settleSaving: SettleSavingUseCase,
    private val updateSavingTerms: UpdateSavingTermsUseCase,
) : ViewModel() {

    private val type = savedState.get<String>(ARG_TYPE)
        ?.let { runCatching { AccountType.valueOf(it) }.getOrNull() } ?: AccountType.WALLET
    private val _state = MutableStateFlow(AccountsUiState(type = type))
    val state: StateFlow<AccountsUiState> = _state.asStateFlow()
    private var profileId: Long? = null

    private val errors = CoroutineExceptionHandler { _, _ -> _state.update { it.copy(message = "Đã xảy ra lỗi không mong muốn") } }

    init {
        viewModelScope.launch(errors) {
            visibleProfile().collectLatest { id ->
                profileId = id
                combine(accounts.observeAccounts(id), transactions.observeAccountBalances(id)) { list, balances ->
                    val byId = balances.associate { it.accountId to it.balance }
                    fun of(t: AccountType) = list.filter { it.type == t }.map { AccountItem(it, byId[it.id] ?: it.initialBalance) }
                        .sortedWith(compareBy<AccountItem> { it.account.archived }.thenBy { it.account.sortOrder })
                    of(type) to of(AccountType.WALLET).filterNot { it.account.archived }
                }.collect { (items, wallets) -> _state.update { it.copy(items = items, wallets = wallets) } }
            }
        }
    }

    fun dismissMessage() = _state.update { it.copy(message = null) }

    /** Thêm xong gọi [onDone] để đóng hộp thoại; lỗi nhập chỉ hiện thông báo, hộp vẫn mở. */
    fun add(input: NewAccountInput, onDone: () -> Unit) {
        val id = profileId ?: return
        val name = input.name.trim()
        val initial = if (input.initialBalance.isBlank()) 0L else Money.parse(input.initialBalance)
        val rate = input.ratePercent.replace(',', '.').toDoubleOrNull()
        val error = when {
            name.isEmpty() -> "Hãy nhập tên"
            initial == null -> "Số tiền không hợp lệ"
            input.ratePercent.isNotBlank() && (rate == null || rate < 0 || rate > MAX_RATE) -> "Lãi suất không hợp lệ"
            else -> null
        }
        if (error != null) return _state.update { it.copy(message = error) }
        // Lãi suất là tỉ lệ (không phải tiền) nên được phép đọc qua Double rồi làm tròn về basis point.
        val bps = rate?.let { Math.round(it * 100).toInt() }
        val term = input.termMonths.toIntOrNull()?.takeIf { it > 0 }
        viewModelScope.launch(errors) {
            val result = if (type == AccountType.SAVING) {
                savingDeposit.open(NewSaving(id, name, initial ?: 0, input.fromWalletId, bps, term, input.depositAt), appZone)
            } else {
                accounts.save(Account(profileId = id, name = name, type = type, initialBalance = initial ?: 0, sortOrder = _state.value.items.size))
            }
            if (result is AppResult.Success) onDone()
            _state.update { it.copy(message = if (result is AppResult.Failure) result.error.toMessage() else "Đã thêm \"$name\"") }
        }
    }

    fun rename(item: AccountItem, name: String, onDone: () -> Unit) = perform(onDone, "Đã đổi tên thành \"${name.trim()}\"") {
        renameAccount(item.account, name)
    }

    /** Số giao dịch của tài khoản — hộp xoá dùng để hỏi chuyển hay xoá giao dịch. */
    fun countTransactions(item: AccountItem, onResult: (Int) -> Unit) {
        val id = profileId ?: return
        viewModelScope.launch(errors) {
            when (val r = accounts.countTransactions(id, item.account.id)) {
                is AppResult.Success -> onResult(r.data)
                is AppResult.Failure -> _state.update { it.copy(message = r.error.toMessage()) }
            }
        }
    }

    fun delete(item: AccountItem, moveToId: Long?, onDone: () -> Unit) = perform(onDone, "Đã xoá \"${item.account.name}\"") {
        deleteAccount(item.account, moveToId)
    }

    fun deposit(item: AccountItem, fromWalletId: Long?, amountText: String, timestamp: Long, onDone: () -> Unit) {
        val from = fromWalletId ?: return _state.update { it.copy(message = "Hãy chọn ví nguồn") }
        val amount = Money.parse(amountText) ?: return _state.update { it.copy(message = "Số tiền không hợp lệ") }
        perform(onDone, "Đã gửi thêm ${Money.format(amount)} vào \"${item.account.name}\"") {
            savingDeposit.deposit(item.account, from, amount, timestamp)
        }
    }

    /** Sửa lãi suất/kỳ hạn/ngày gửi; lỗi nhập chỉ hiện thông báo, hộp vẫn mở. */
    fun updateTerms(item: AccountItem, input: SavingTermsInput, onDone: () -> Unit) {
        val rate = input.ratePercent.replace(',', '.').toDoubleOrNull()
        if (input.ratePercent.isNotBlank() && (rate == null || rate < 0 || rate > MAX_RATE)) {
            return _state.update { it.copy(message = "Lãi suất không hợp lệ") }
        }
        if (input.termMonths.isNotBlank() && (input.termMonths.toIntOrNull() ?: 0) <= 0) {
            return _state.update { it.copy(message = "Kỳ hạn phải lớn hơn 0 tháng") }
        }
        // Lãi suất là tỉ lệ (không phải tiền) nên đọc qua Double rồi làm tròn về basis point như khi mở sổ.
        val terms = SavingTerms(rate?.let { Math.round(it * 100).toInt() }, input.termMonths.toIntOrNull(), input.startAt)
        perform(onDone, "Đã cập nhật lãi suất/kỳ hạn \"${item.account.name}\"") {
            updateSavingTerms(item.account, terms, System.currentTimeMillis(), appZone)
        }
    }

    /** Tất toán / gửi tiếp kỳ mới; lỗi nhập chỉ hiện thông báo, hộp vẫn mở. */
    fun settle(item: AccountItem, input: SettleInput, onDone: () -> Unit) {
        val interest = if (input.interest.isBlank()) 0L else Money.parse(input.interest)
            ?: return _state.update { it.copy(message = "Tiền lãi không hợp lệ") }
        val renewal = if (!input.renew) null else {
            val rate = input.ratePercent.replace(',', '.').toDoubleOrNull()
            if (input.ratePercent.isNotBlank() && (rate == null || rate < 0 || rate > MAX_RATE)) {
                return _state.update { it.copy(message = "Lãi suất không hợp lệ") }
            }
            val term = input.termMonths.toIntOrNull()?.takeIf { it > 0 } ?: return _state.update { it.copy(message = "Nhập kỳ hạn mới (tháng)") }
            // Lãi suất là tỉ lệ (không phải tiền) nên đọc qua Double rồi làm tròn về basis point như khi mở sổ.
            SavingRenewal(rate?.let { Math.round(it * 100).toInt() }, term, input.interestToWallet)
        }
        val now = System.currentTimeMillis()
        val success = if (renewal != null) "Đã gửi tiếp \"${item.account.name}\" kỳ ${renewal.termMonths} tháng"
        else "Đã tất toán \"${item.account.name}\" về ví"
        perform(onDone, success) {
            settleSaving(SavingSettlement(item.account, item.balance, interest, now, renewal, input.walletId), appZone)
        }
    }

    private fun perform(onDone: () -> Unit, success: String, block: suspend () -> AppResult<Unit>) {
        viewModelScope.launch(errors) {
            val r = block()
            if (r is AppResult.Success) onDone()
            _state.update { it.copy(message = if (r is AppResult.Failure) r.error.toMessage() else success) }
        }
    }

    fun setArchived(item: AccountItem, archived: Boolean) {
        val id = profileId ?: return
        viewModelScope.launch(errors) { accounts.setArchived(id, item.account.id, archived) }
    }

    /** Rút một phần hoặc rút hết (sổ tự lưu trữ) kèm tiền lãi; lỗi nhập chỉ hiện thông báo, hộp vẫn mở. */
    fun withdraw(item: AccountItem, input: WithdrawInput, onDone: () -> Unit) {
        val wallet = input.toWalletId ?: return _state.update { it.copy(message = "Hãy chọn ví nhận") }
        val amount = Money.parse(input.amount) ?: return _state.update { it.copy(message = "Số tiền rút không hợp lệ") }
        val interest = if (input.interest.isBlank()) 0L else Money.parse(input.interest)
            ?: return _state.update { it.copy(message = "Tiền lãi không hợp lệ") }
        val request = SavingWithdrawal(item.account, item.balance, wallet, amount, input.at, archiveWhenEmpty = true, interest = interest)
        val withInterest = if (interest > 0) " (gồm lãi ${Money.format(interest)})" else ""
        perform(onDone, "Đã rút ${Money.format(amount + interest)}$withInterest từ \"${item.account.name}\"") { withdrawSaving(request) }
    }

    /** Đặt số dư của [item] thành [target]; xong gọi [onDone] để đóng hộp thoại. */
    fun adjust(item: AccountItem, target: Long, onDone: () -> Unit) {
        viewModelScope.launch(errors) {
            val message = when (val result = adjustBalance.account(item.account, item.balance, target, System.currentTimeMillis())) {
                is AppResult.Success -> { onDone(); "Đã đặt số dư \"${item.account.name}\" thành ${Money.format(target)}" }
                is AppResult.Failure -> result.error.toMessage()
            }
            _state.update { it.copy(message = message) }
        }
    }

    companion object {
        const val ARG_TYPE = "type"
        private const val MAX_RATE = 100.0
    }
}
