package vn.smartfinance.ui.feature.review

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
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.Transaction
import vn.smartfinance.domain.repository.AccountRepository
import vn.smartfinance.domain.repository.CategoryRepository
import vn.smartfinance.domain.repository.ProfileRepository
import vn.smartfinance.domain.repository.TransactionRepository
import vn.smartfinance.domain.usecase.EntryType
import vn.smartfinance.domain.usecase.SaveTransactionUseCase
import vn.smartfinance.domain.usecase.TransactionDraft
import javax.inject.Inject
import kotlin.math.abs

data class PendingReviewUiState(
    val loading: Boolean = true,
    val pending: List<Transaction> = emptyList(),
    val walletNames: Map<Long, String> = emptyMap(),
    val categories: List<Category> = emptyList(),
    /** Lịch sử gần đây để gợi ý ghi chú. */
    val history: List<Transaction> = emptyList(),
    val message: String? = null,
)

/** Duyệt từng giao dịch PENDING_NOTE: chọn danh mục, ghi chú ⇒ CONFIRMED (qua SaveTransactionUseCase). */
@HiltViewModel
class PendingReviewViewModel @Inject constructor(
    profiles: ProfileRepository,
    private val transactions: TransactionRepository,
    private val accounts: AccountRepository,
    private val categories: CategoryRepository,
    private val saveTransaction: SaveTransactionUseCase,
) : ViewModel() {
    private val _state = MutableStateFlow(PendingReviewUiState())
    val state: StateFlow<PendingReviewUiState> = _state.asStateFlow()
    private var profileId: Long? = null
    private val errors = CoroutineExceptionHandler { _, _ -> _state.update { it.copy(loading = false, message = "Đã xảy ra lỗi") } }

    init {
        viewModelScope.launch(errors) {
            profiles.observeActiveProfileId().filterNotNull().distinctUntilChanged().collectLatest { id ->
                profileId = id
                val now = System.currentTimeMillis()
                combine(
                    transactions.observePendingNotes(id),
                    accounts.observeAccounts(id),
                    categories.observeCategories(id),
                    transactions.observeTransactions(id, now - HISTORY_WINDOW, now + DAY),
                ) { pending, accountList, categoryList, history ->
                    PendingReviewUiState(
                        loading = false,
                        pending = pending,
                        walletNames = accountList.associate { it.id to it.name },
                        categories = categoryList,
                        history = history,
                    )
                }.collect { next -> _state.update { next.copy(message = it.message) } }
            }
        }
    }

    fun confirm(tx: Transaction, note: String, categoryId: Long) {
        if (note.isBlank()) {
            _state.update { it.copy(message = "Hãy nhập ghi chú") }
            return
        }
        viewModelScope.launch(errors) {
            val draft = TransactionDraft(
                profileId = tx.profileId,
                type = if (tx.amount > 0) EntryType.INCOME else EntryType.EXPENSE,
                amount = abs(tx.amount),
                walletId = tx.walletId,
                timestamp = tx.timestamp,
                categoryId = categoryId,
                note = note,
                event = tx.event,
                personName = tx.personName,
                excludeFromReport = tx.excludeFromReport,
                original = tx,
            )
            val result = saveTransaction(draft)
            if (result is AppResult.Failure) _state.update { it.copy(message = describe(result.error)) }
        }
    }

    fun delete(tx: Transaction) {
        val id = profileId ?: return
        viewModelScope.launch(errors) {
            val result = transactions.delete(id, tx.id)
            _state.update { it.copy(message = if (result is AppResult.Success) "Đã xoá giao dịch" else "Không xoá được") }
        }
    }

    fun consumeMessage() = _state.update { it.copy(message = null) }

    private fun describe(error: AppError) = (error as? AppError.Validation)?.reason ?: "Không lưu được giao dịch"

    companion object {
        private const val DAY = 24 * 60 * 60 * 1000L
        private const val HISTORY_WINDOW = 180 * DAY

        /** Danh mục hợp chiều tiền (không gồm Vay & Nợ — cần đối tượng, sửa ở màn chi tiết). */
        fun accepts(kind: CategoryKind, amount: Long): Boolean = when (kind) {
            CategoryKind.ADJUSTMENT -> true
            CategoryKind.INCOME -> amount > 0
            CategoryKind.EXPENSE -> amount < 0
            else -> false
        }
    }
}
