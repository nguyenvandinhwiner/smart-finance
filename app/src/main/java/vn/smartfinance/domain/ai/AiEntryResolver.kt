package vn.smartfinance.domain.ai

import vn.smartfinance.domain.finance.TransactionFilters
import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.usecase.CaptureTransactionUseCase
import vn.smartfinance.domain.usecase.EntryType
import vn.smartfinance.domain.usecase.SaveTransactionUseCase

/** Một khoản AI đã gắn với danh mục/ví thật của hồ sơ — đúng những gì sẽ được lưu. [amount] đã có dấu. */
data class ResolvedEntry(
    val amount: Long,
    val categoryId: Long,
    val categoryName: String,
    val categoryKind: CategoryKind,
    val walletId: Long,
    val walletName: String,
    val note: String?,
    val personName: String?,
)

/** Ánh xạ tên danh mục/ví do AI trả về sang dữ liệu thật; tên lạ ⇒ danh mục dự phòng cùng chiều tiền. */
object AiEntryResolver {

    fun resolve(entry: AiDraftEntry, categories: List<Category>, accounts: List<Account>): ResolvedEntry? {
        val category = category(categories, entry.categoryName, entry.kind) ?: return null
        val wallet = wallet(accounts, entry.wallet) ?: return null
        val positive = SaveTransactionUseCase.isPositive(category.kind, EntryType.EXPENSE)
        return ResolvedEntry(
            amount = if (positive) entry.amount else -entry.amount,
            categoryId = category.id, categoryName = category.name, categoryKind = category.kind,
            walletId = wallet.id, walletName = wallet.name,
            note = entry.note, personName = entry.personName,
        )
    }

    /** Danh mục cùng loại có tên khớp (không dấu); nếu không có: "Khác"/"Thu Nhập Khác"/danh mục con đầu tiên của loại nợ. */
    fun category(categories: List<Category>, name: String?, kind: CategoryKind): Category? {
        val candidates = categories.filter { !it.hidden && it.kind == kind && !isDebtGroup(it, categories) }
        name?.let(TransactionFilters::normalize)?.let { key ->
            candidates.firstOrNull { TransactionFilters.normalize(it.name) == key }?.let { return it }
        }
        val fallbackName = when (kind) {
            CategoryKind.EXPENSE -> CaptureTransactionUseCase.EXPENSE_FALLBACK
            CategoryKind.INCOME -> CaptureTransactionUseCase.INCOME_FALLBACK
            else -> null
        }
        return candidates.firstOrNull { fallbackName != null && it.name.equals(fallbackName, ignoreCase = true) }
            ?: candidates.firstOrNull { it.parentId != null }
            ?: candidates.firstOrNull()
    }

    /** Thẻ ⇒ "Tiền Thẻ"; tiền mặt hoặc không nói ⇒ "Tiền Mặt"; rồi ví thanh toán đầu tiên. */
    fun wallet(accounts: List<Account>, hint: WalletHint?): Account? {
        val usable = accounts.filter { !it.archived && it.type != AccountType.DEBT_BOOK }
        val preferred = if (hint == WalletHint.CARD) CaptureTransactionUseCase.CARD_WALLET else CASH_WALLET
        return usable.firstOrNull { it.name.equals(preferred, ignoreCase = true) }
            ?: usable.firstOrNull { it.type == AccountType.WALLET }
            ?: usable.firstOrNull()
    }

    /** Nhóm cha "Vay & Nợ" mang loại LEND nhưng không dùng để ghi khoản nợ (dùng các danh mục con). */
    fun isDebtGroup(category: Category, all: List<Category>): Boolean =
        category.kind.isDebt && all.any { it.parentId == category.id }

    const val CASH_WALLET = "Tiền Mặt"
}
