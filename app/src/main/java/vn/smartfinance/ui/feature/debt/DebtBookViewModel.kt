package vn.smartfinance.ui.feature.debt

import vn.smartfinance.domain.usecase.ObserveVisibleProfileUseCase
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
import vn.smartfinance.domain.finance.DebtBookBuilder
import vn.smartfinance.domain.finance.DebtLoan
import vn.smartfinance.domain.finance.DebtSummary
import vn.smartfinance.domain.finance.PersonDebt
import vn.smartfinance.domain.finance.TransactionFilters
import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.domain.model.Transaction
import vn.smartfinance.domain.repository.AccountRepository
import vn.smartfinance.domain.repository.CategoryRepository
import vn.smartfinance.domain.repository.ProfileRepository
import vn.smartfinance.domain.repository.TransactionRepository
import vn.smartfinance.domain.usecase.AdjustBalanceUseCase
import vn.smartfinance.domain.usecase.DeletePersonDebtUseCase
import vn.smartfinance.domain.usecase.RecordDebtRepaymentUseCase
import vn.smartfinance.ui.components.toMessage
import javax.inject.Inject

data class DebtBookUiState(
    val loading: Boolean = true,
    val people: List<PersonDebt> = emptyList(),
    val summary: DebtSummary = DebtSummary(0, 0),
    /** Ví nhận/chi tiền khi ghi nhận trả nợ (không gồm Sổ Nợ và ví đã lưu trữ). */
    val wallets: List<Account> = emptyList(),
    val categoryNames: Map<Long, String> = emptyMap(),
    val showSettled: Boolean = false,
    val message: String? = null,
    /** Đối tượng vừa xoá — còn giữ để bấm "Hoàn tác". */
    val deleted: DeletedPerson? = null,
) {
    val visiblePeople: List<PersonDebt> get() = if (showSettled) people else people.filter { it.outstanding != 0L }

    /** Lọc theo tên, không phân biệt hoa thường và dấu ("phong" khớp "Phòng Kỹ thuật"). */
    fun matching(query: String): List<PersonDebt> {
        val key = TransactionFilters.normalize(query)
        return if (key.isEmpty()) visiblePeople else visiblePeople.filter { TransactionFilters.normalize(it.displayName).contains(key) }
    }
}

/** Các giao dịch vừa xoá cùng một đối tượng, để hoàn tác. */
data class DeletedPerson(val name: String, val transactions: List<Transaction>)

/** Khoản đang mở hộp "Ghi nhận trả nợ". */
data class RepaymentTarget(val person: PersonDebt, val loan: DebtLoan)

@HiltViewModel
class DebtBookViewModel @Inject constructor(
    private val visibleProfile: ObserveVisibleProfileUseCase,
    private val profiles: ProfileRepository,
    private val transactions: TransactionRepository,
    private val categories: CategoryRepository,
    private val accounts: AccountRepository,
    private val recordRepayment: RecordDebtRepaymentUseCase,
    private val adjustBalance: AdjustBalanceUseCase,
    private val deletePerson: DeletePersonDebtUseCase,
) : ViewModel() {

    private val _state = MutableStateFlow(DebtBookUiState())
    val state: StateFlow<DebtBookUiState> = _state.asStateFlow()
    private var profileId: Long? = null

    private val errors = CoroutineExceptionHandler { _, _ ->
        _state.update { it.copy(loading = false, message = "Đã xảy ra lỗi không mong muốn") }
    }

    init {
        viewModelScope.launch(errors) {
            visibleProfile().collectLatest { id ->
                profileId = id
                combine(
                    transactions.observeDebtTransactions(id),
                    categories.observeCategories(id, includeHidden = true),
                    accounts.observeAccounts(id),
                ) { debtTx, cats, accountList ->
                    val people = DebtBookBuilder.build(debtTx, cats.associateBy { it.id }, accountList.associate { it.id to it.type })
                    _state.update {
                        it.copy(
                            loading = false,
                            people = people,
                            summary = DebtBookBuilder.summarize(people),
                            wallets = accountList.filter { a -> a.type != AccountType.DEBT_BOOK && !a.archived },
                            categoryNames = cats.associate { c -> c.id to c.name },
                        )
                    }
                }.collect {}
            }
        }
    }

    fun toggleSettled() = _state.update { it.copy(showSettled = !it.showSettled) }
    fun dismissMessage() = _state.update { it.copy(message = null) }

    /** Ví mặc định: ví của giao dịch gốc nếu còn dùng được, không thì ví đầu tiên. */
    fun defaultWalletId(loan: DebtLoan): Long? =
        _state.value.wallets.firstOrNull { it.id == loan.originWalletId }?.id ?: _state.value.wallets.firstOrNull()?.id

    fun record(target: RepaymentTarget, amountText: String, walletId: Long?) {
        val id = profileId ?: return
        val amount = Money.parse(amountText)
        if (amount == null || walletId == null) {
            _state.update { it.copy(message = if (walletId == null) "Hãy chọn ví" else "Số tiền không hợp lệ") }
            return
        }
        val personName = target.person.displayName.takeIf { target.person.key.isNotEmpty() }
        viewModelScope.launch(errors) {
            val result = recordRepayment(id, personName, target.loan, amount, walletId, System.currentTimeMillis())
            val verb = if (target.loan.outstanding > 0) "thu nợ" else "trả nợ"
            val message = when (result) {
                is AppResult.Success -> "Đã ghi nhận $verb ${Money.format(amount)} — ${target.person.displayName}"
                is AppResult.Failure -> result.error.toMessage()
            }
            _state.update { it.copy(message = message) }
        }
    }

    /** Đặt số nợ còn lại của [person] thành [target] (dương = họ nợ mình, âm = mình nợ họ). */
    fun adjust(person: PersonDebt, target: Long, onDone: () -> Unit) {
        val id = profileId ?: return
        viewModelScope.launch(errors) {
            val message = when (val result = adjustBalance.person(id, person, target, System.currentTimeMillis())) {
                is AppResult.Success -> { onDone(); "Đã hiệu chỉnh số nợ với ${person.displayName}" }
                is AppResult.Failure -> result.error.toMessage()
            }
            _state.update { it.copy(message = message) }
        }
    }

    /** Xoá [person] khỏi Sổ Nợ (mọi giao dịch nợ ghi tên họ); giữ lại để hoàn tác. */
    fun delete(person: PersonDebt) {
        val id = profileId ?: return
        viewModelScope.launch(errors) {
            when (val result = deletePerson(id, person)) {
                is AppResult.Success -> _state.update { it.copy(deleted = DeletedPerson(person.displayName, result.data)) }
                is AppResult.Failure -> _state.update { it.copy(message = result.error.toMessage()) }
            }
        }
    }

    fun undoDelete() {
        val removed = _state.value.deleted ?: return
        _state.update { it.copy(deleted = null) }
        viewModelScope.launch(errors) {
            val result = deletePerson.restore(removed.transactions)
            if (result is AppResult.Failure) _state.update { it.copy(message = result.error.toMessage()) }
        }
    }

    fun forgetDeleted() = _state.update { it.copy(deleted = null) }
}
