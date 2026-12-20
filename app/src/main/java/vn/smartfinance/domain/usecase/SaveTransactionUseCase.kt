package vn.smartfinance.domain.usecase

import kotlinx.coroutines.flow.first
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.core.common.map
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.Transaction
import vn.smartfinance.domain.model.TransactionStatus
import vn.smartfinance.domain.repository.CategoryRepository
import vn.smartfinance.domain.repository.TransactionRepository
import javax.inject.Inject

/** 4 kiểu nhập ở màn "+": quyết định danh mục được chọn và dấu của số tiền. */
enum class EntryType { EXPENSE, INCOME, TRANSFER, DEBT }

/** Dữ liệu màn nhập; [amount] luôn dương — dấu do use case quyết định theo loại danh mục. */
data class TransactionDraft(
    val profileId: Long,
    val type: EntryType,
    val amount: Long,
    val walletId: Long,
    val timestamp: Long,
    val categoryId: Long? = null,
    /** Ví nhận, chỉ dùng cho [EntryType.TRANSFER]. */
    val toWalletId: Long? = null,
    val note: String? = null,
    val event: String? = null,
    val personName: String? = null,
    val excludeFromReport: Boolean = false,
    /** Giao dịch đang sửa (null = thêm mới): giữ nguyên mã nợ, nguồn, dedupHash. */
    val original: Transaction? = null,
)

/**
 * Thêm/sửa giao dịch nhập tay.
 * - Dấu: Chi/Cho Vay/Trả Nợ âm; Thu/Thu Nợ/Đi Vay dương; Điều Chỉnh theo kiểu Chi hay Thu.
 * - Khoản Cho Vay/Đi Vay mới được cấp mã `__transaction__` để các lần trả sau nối vào; Cho Vay có `__type__ = 2`
 *   như dữ liệu gốc.
 * - Chuyển khoản nội bộ = 2 vế (−ví nguồn, +ví đích) chung mã, loại khỏi báo cáo, ghi trong 1 DB transaction.
 * - Sửa một giao dịch PENDING_NOTE và có ghi chú ⇒ chuyển sang CONFIRMED.
 */
class SaveTransactionUseCase @Inject constructor(
    private val transactions: TransactionRepository,
    private val categories: CategoryRepository,
) {
    /** Trả id giao dịch đã lưu (chuyển khoản: id vế ví nguồn) — để gắn ảnh đính kèm. */
    suspend operator fun invoke(draft: TransactionDraft): AppResult<Long> {
        validate(draft)?.let { return AppResult.Failure(AppError.Validation(it)) }
        if (draft.type == EntryType.TRANSFER) return saveTransfer(draft)
        val all = categories.observeCategories(draft.profileId, includeHidden = true).first()
        val category = all.firstOrNull { it.id == draft.categoryId }
            ?: return AppResult.Failure(AppError.Validation("Hãy chọn danh mục"))
        if (draft.type == EntryType.DEBT && !category.kind.isDebt) {
            return AppResult.Failure(AppError.Validation("Hãy chọn danh mục Vay & Nợ"))
        }
        val transaction = buildTransaction(draft, category)
        return if (draft.original == null) transactions.add(transaction) else transactions.update(transaction).map { transaction.id }
    }

    private fun validate(draft: TransactionDraft): String? = when {
        draft.amount <= 0 -> "Số tiền phải lớn hơn 0"
        draft.type == EntryType.TRANSFER && draft.original != null -> "Không sửa được cả cặp chuyển khoản; hãy sửa từng giao dịch"
        draft.type == EntryType.TRANSFER && (draft.toWalletId == null || draft.toWalletId == draft.walletId) ->
            "Hãy chọn ví nhận khác ví chuyển"
        draft.type == EntryType.DEBT && draft.personName.isNullOrBlank() -> "Hãy nhập đối tượng vay/nợ"
        else -> null
    }

    private fun buildTransaction(draft: TransactionDraft, category: Category): Transaction {
        val signed = if (isPositive(category.kind, draft.type)) draft.amount else -draft.amount
        val original = draft.original
        val opensLoan = category.kind == CategoryKind.LEND || category.kind == CategoryKind.BORROW
        val code = original?.linkedTransactionCode ?: if (opensLoan && original == null) newCode() else null
        val note = draft.note?.trim()?.takeIf(String::isNotEmpty)
        val status = when {
            original == null -> TransactionStatus.CONFIRMED
            original.status == TransactionStatus.PENDING_NOTE && note != null -> TransactionStatus.CONFIRMED
            else -> original.status
        }
        val base = original ?: Transaction(profileId = draft.profileId, timestamp = draft.timestamp, amount = 0, walletId = 0, categoryId = 0)
        return base.copy(
            timestamp = draft.timestamp,
            amount = signed,
            walletId = draft.walletId,
            categoryId = category.id,
            excludeFromReport = draft.excludeFromReport,
            event = draft.event?.trim()?.takeIf(String::isNotEmpty),
            note = note,
            linkedTransactionCode = code,
            transactionType = if (original != null) original.transactionType else LOAN_OPEN_TYPE.takeIf { category.kind == CategoryKind.LEND },
            personName = draft.personName?.trim()?.takeIf(String::isNotEmpty),
            status = status,
        )
    }

    private suspend fun saveTransfer(draft: TransactionDraft): AppResult<Long> {
        val category = when (val found = transferCategory(draft.profileId)) {
            is AppResult.Success -> found.data
            is AppResult.Failure -> return found
        }
        val code = newCode()
        val note = draft.note?.trim()?.takeIf(String::isNotEmpty) ?: TRANSFER_NAME
        val leg = Transaction(
            profileId = draft.profileId, timestamp = draft.timestamp, amount = -draft.amount, walletId = draft.walletId,
            categoryId = category, excludeFromReport = true, event = draft.event?.trim()?.takeIf(String::isNotEmpty),
            note = note, linkedTransactionCode = code,
        )
        val toWallet = draft.toWalletId ?: return AppResult.Failure(AppError.Validation("Hãy chọn ví nhận"))
        return transactions.addAll(listOf(leg, leg.copy(amount = draft.amount, walletId = toWallet))).map { it.first() }
    }

    /** Danh mục "Chuyển Khoản Nội Bộ" (loại Điều Chỉnh); tạo ở cấp cha nếu hồ sơ chưa có. */
    private suspend fun transferCategory(profileId: Long): AppResult<Long> {
        val existing = categories.observeCategories(profileId, includeHidden = true).first()
            .firstOrNull { it.kind == CategoryKind.ADJUSTMENT && it.name.equals(TRANSFER_NAME, ignoreCase = true) }
        return existing?.let { AppResult.Success(it.id) } ?: categories.save(
            Category(profileId = profileId, name = TRANSFER_NAME, kind = CategoryKind.ADJUSTMENT, color = "#7F8C8D", icon = "swap_horiz"),
        )
    }

    /** Mã số dạng chuỗi chữ số như cột `__transaction__` gốc. */
    private fun newCode(): String = System.currentTimeMillis().toString()

    companion object {
        const val TRANSFER_NAME = "Chuyển Khoản Nội Bộ"
        const val LOAN_OPEN_TYPE = "2"

        fun isPositive(kind: CategoryKind, type: EntryType): Boolean = when (kind) {
            CategoryKind.INCOME, CategoryKind.COLLECT_DEBT, CategoryKind.BORROW -> true
            CategoryKind.EXPENSE, CategoryKind.LEND, CategoryKind.REPAY_DEBT -> false
            CategoryKind.ADJUSTMENT -> type == EntryType.INCOME
        }
    }
}
