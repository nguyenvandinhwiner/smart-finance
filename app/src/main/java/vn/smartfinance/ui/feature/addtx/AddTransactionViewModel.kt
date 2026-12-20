package vn.smartfinance.ui.feature.addtx

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.finance.NoteSuggester
import vn.smartfinance.domain.finance.TransactionFilters
import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.domain.model.Attachment
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.Transaction
import vn.smartfinance.domain.repository.AccountRepository
import vn.smartfinance.domain.repository.AttachmentRepository
import vn.smartfinance.domain.repository.CategoryRepository
import vn.smartfinance.domain.repository.ProfileRepository
import vn.smartfinance.domain.repository.TransactionRepository
import vn.smartfinance.domain.usecase.EntryType
import vn.smartfinance.domain.usecase.SaveTransactionUseCase
import vn.smartfinance.domain.usecase.TransactionDraft
import vn.smartfinance.ui.components.toMessage
import javax.inject.Inject
import kotlin.math.abs

@HiltViewModel
class AddTransactionViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val profiles: ProfileRepository,
    private val transactions: TransactionRepository,
    private val accounts: AccountRepository,
    private val categories: CategoryRepository,
    private val saveTransaction: SaveTransactionUseCase,
    private val attachmentRepo: AttachmentRepository,
) : ViewModel() {

    private val editId = savedState.get<Long>(ARG_ID)?.takeIf { it > 0 }
    private val initialType = savedState.get<String>(ARG_TYPE)?.let { runCatching { EntryType.valueOf(it) }.getOrNull() }
    private val initialPerson = savedState.get<String>(ARG_PERSON).orEmpty()

    private val _state = MutableStateFlow(AddTransactionUiState())
    val state: StateFlow<AddTransactionUiState> = _state.asStateFlow()
    private var profileId: Long? = null
    private var history: List<Transaction> = emptyList()

    private val errors = CoroutineExceptionHandler { _, _ ->
        _state.update { it.copy(loading = false, saving = false, error = "Đã xảy ra lỗi không mong muốn") }
    }

    init {
        viewModelScope.launch(errors) { load() }
    }

    private suspend fun load() {
        val id = profiles.observeActiveProfileId().first() ?: return _state.update { it.copy(loading = false, error = "Chưa chọn hồ sơ") }
        profileId = id
        val now = System.currentTimeMillis()
        history = transactions.observeTransactions(id, now - HISTORY_WINDOW, Long.MAX_VALUE).first()
        val cats = categories.observeCategories(id, includeHidden = true).first()
        val people = transactions.observeDebtTransactions(id).first()
            .mapNotNull { it.personName?.trim()?.takeIf(String::isNotEmpty) }.distinctBy { it.lowercase() }
        val original = editId?.let { (transactions.get(id, it) as? AppResult.Success)?.data }
        val wallets = accounts.observeAccounts(id).first()
            .filter { it.type != AccountType.DEBT_BOOK || it.id == original?.walletId }
            .filter { !it.archived || it.id == original?.walletId }
        val base = AddTransactionUiState(
            loading = false, wallets = wallets, categories = cats, people = people,
            events = TransactionFilters.distinctEvents(history),
            walletId = wallets.firstOrNull { it.type == AccountType.WALLET }?.id ?: wallets.firstOrNull()?.id,
        )
        _state.value = if (original != null) prefill(base, original) else newEntry(base)
        refreshSuggestions()
        if (original != null) {
            viewModelScope.launch(errors) {
                attachmentRepo.observe(id, original.id).collect { list -> _state.update { it.copy(attachments = list) } }
            }
        }
    }

    private fun prefill(base: AddTransactionUiState, tx: Transaction) = base.copy(
        original = tx,
        type = inferEntryType(tx, base.categories.firstOrNull { it.id == tx.categoryId }?.kind),
        amountText = abs(tx.amount).toString(),
        walletId = tx.walletId,
        categoryId = tx.categoryId,
        timestamp = tx.timestamp,
        note = tx.note.orEmpty(),
        event = tx.event.orEmpty(),
        person = tx.personName.orEmpty(),
        excludeFromReport = tx.excludeFromReport,
    )

    private fun newEntry(base: AddTransactionUiState): AddTransactionUiState {
        val type = initialType ?: EntryType.EXPENSE
        val lend = base.categories.filter { it.kind == CategoryKind.LEND }.let { list -> list.firstOrNull { it.parentId != null } ?: list.firstOrNull() }
        return base.copy(type = type, person = initialPerson, categoryId = lend?.id?.takeIf { type == EntryType.DEBT })
    }

    fun setType(type: EntryType) {
        _state.update { s ->
            val keep = s.category?.let { type.accepts(it.kind) } == true
            val exclude = when {
                type == EntryType.TRANSFER -> true
                s.type == EntryType.TRANSFER -> false
                else -> s.excludeFromReport
            }
            s.copy(type = type, categoryId = if (keep) s.categoryId else null, excludeFromReport = exclude)
        }
        refreshSuggestions()
    }

    fun setAmount(text: String) = _state.update { it.copy(amountText = text.take(MAX_INPUT)) }
    fun setWallet(id: Long) = _state.update { it.copy(walletId = id) }
    fun setToWallet(id: Long) = _state.update { it.copy(toWalletId = id) }
    fun setTimestamp(millis: Long) = _state.update { it.copy(timestamp = millis) }
    fun setEvent(text: String) = _state.update { it.copy(event = text.take(MAX_INPUT)) }
    fun setPerson(text: String) = _state.update { it.copy(person = text.take(MAX_INPUT)) }
    fun setExclude(value: Boolean) = _state.update { it.copy(excludeFromReport = value) }
    fun dismissError() = _state.update { it.copy(error = null) }

    fun setCategory(id: Long?) {
        _state.update { it.copy(categoryId = id) }
        refreshSuggestions()
    }

    fun setNote(text: String) {
        _state.update { it.copy(note = text.take(MAX_NOTE)) }
        refreshSuggestions()
    }

    private fun refreshSuggestions() = _state.update {
        it.copy(noteSuggestions = NoteSuggester.suggest(history, it.categoryId, it.note))
    }

    /** Chép ảnh người dùng chọn vào bộ nhớ app ngay (quyền đọc của trình chọn ảnh chỉ tạm thời). */
    fun addImages(uris: List<String>) {
        val room = MAX_IMAGES - _state.value.imageCount
        if (uris.isEmpty()) return
        if (room <= 0) return _state.update { it.copy(error = "Tối đa $MAX_IMAGES ảnh cho một giao dịch") }
        _state.update { it.copy(importingImages = true) }
        viewModelScope.launch(errors) {
            var failed = 0
            uris.take(room).forEach { uri ->
                when (val r = attachmentRepo.importImage(uri)) {
                    is AppResult.Success -> _state.update { it.copy(pendingImages = it.pendingImages + r.data) }
                    is AppResult.Failure -> failed++
                }
            }
            _state.update {
                it.copy(importingImages = false, error = if (failed > 0) "Không đọc được $failed ảnh" else it.error)
            }
        }
    }

    fun removePendingImage(fileName: String) {
        _state.update { it.copy(pendingImages = it.pendingImages - fileName) }
        viewModelScope.launch(errors) { attachmentRepo.discard(listOf(fileName)) }
    }

    fun removeAttachment(attachment: Attachment) {
        val id = profileId ?: return
        viewModelScope.launch(errors) {
            val r = attachmentRepo.delete(id, attachment)
            if (r is AppResult.Failure) _state.update { it.copy(error = r.error.toMessage()) }
        }
    }

    fun save() {
        val s = _state.value
        val id = profileId ?: return
        if (s.saving) return
        val amount = s.parsedAmount ?: return _state.update { it.copy(error = "Số tiền không hợp lệ (vd 50000, 50k, 1,5tr)") }
        val wallet = s.walletId ?: return _state.update { it.copy(error = "Hãy chọn ví") }
        val draft = TransactionDraft(
            profileId = id, type = s.type, amount = amount, walletId = wallet, timestamp = s.timestamp,
            categoryId = s.categoryId, toWalletId = s.toWalletId, note = s.note, event = s.event,
            personName = s.person, excludeFromReport = s.excludeFromReport, original = s.original,
        )
        _state.update { it.copy(saving = true) }
        viewModelScope.launch(errors) {
            when (val result = saveTransaction(draft)) {
                is AppResult.Success -> {
                    val attached = attachmentRepo.attach(id, result.data, _state.value.pendingImages)
                    if (attached is AppResult.Success) {
                        _state.update { it.copy(saving = false, done = true, pendingImages = emptyList()) }
                    } else {
                        // Giao dịch đã lưu: chuyển sang chế độ sửa để bấm Lưu lại chỉ gắn ảnh, không tạo trùng.
                        val saved = (transactions.get(id, result.data) as? AppResult.Success)?.data
                        _state.update {
                            it.copy(saving = false, original = it.original ?: saved, error = "Đã lưu giao dịch nhưng chưa gắn được ảnh, hãy bấm Lưu lại")
                        }
                    }
                }
                is AppResult.Failure -> _state.update { it.copy(saving = false, error = result.error.toMessage()) }
            }
        }
    }

    fun delete() {
        val id = profileId ?: return
        val tx = _state.value.original ?: return
        viewModelScope.launch(errors) {
            when (val result = transactions.delete(id, tx.id)) {
                is AppResult.Success -> _state.update { it.copy(done = true) }
                is AppResult.Failure -> _state.update { it.copy(error = result.error.toMessage()) }
            }
        }
    }

    companion object {
        const val ARG_ID = "id"
        const val ARG_TYPE = "type"
        const val ARG_PERSON = "person"
        private const val HISTORY_WINDOW = 365L * 24 * 60 * 60 * 1000
        private const val MAX_INPUT = 80
        private const val MAX_NOTE = 500
        const val MAX_IMAGES = 10
    }
}
