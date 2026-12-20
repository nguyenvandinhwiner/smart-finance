package vn.smartfinance.ui.feature.addtx

import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.model.Attachment
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.Transaction
import vn.smartfinance.domain.usecase.EntryType

data class AddTransactionUiState(
    val loading: Boolean = true,
    val original: Transaction? = null,
    val type: EntryType = EntryType.EXPENSE,
    val amountText: String = "",
    val walletId: Long? = null,
    val toWalletId: Long? = null,
    val categoryId: Long? = null,
    val timestamp: Long = System.currentTimeMillis(),
    val note: String = "",
    val event: String = "",
    val person: String = "",
    val excludeFromReport: Boolean = false,
    val wallets: List<Account> = emptyList(),
    val categories: List<Category> = emptyList(),
    val noteSuggestions: List<String> = emptyList(),
    val people: List<String> = emptyList(),
    val events: List<String> = emptyList(),
    /** Ảnh đã gắn (khi sửa giao dịch). */
    val attachments: List<Attachment> = emptyList(),
    /** Ảnh vừa chọn, gắn vào giao dịch khi bấm Lưu. */
    val pendingImages: List<String> = emptyList(),
    val importingImages: Boolean = false,
    val saving: Boolean = false,
    val error: String? = null,
    /** Đã lưu/xoá xong ⇒ màn hình tự đóng. */
    val done: Boolean = false,
) {
    val isEdit: Boolean get() = original != null
    val parsedAmount: Long? get() = Money.parse(amountText)
    val category: Category? get() = categories.firstOrNull { it.id == categoryId }
    val parentCategory: Category? get() = category?.parentId?.let { id -> categories.firstOrNull { it.id == id } }
    val imageCount: Int get() = attachments.size + pendingImages.size
}

/** Loại danh mục hiển thị cho từng kiểu nhập. */
fun EntryType.accepts(kind: CategoryKind): Boolean = when (this) {
    EntryType.EXPENSE -> kind == CategoryKind.EXPENSE || kind == CategoryKind.ADJUSTMENT
    EntryType.INCOME -> kind == CategoryKind.INCOME || kind == CategoryKind.ADJUSTMENT
    EntryType.DEBT -> kind.isDebt
    EntryType.TRANSFER -> false
}

fun EntryType.label(): String = when (this) {
    EntryType.EXPENSE -> "Chi tiêu"
    EntryType.INCOME -> "Thu nhập"
    EntryType.TRANSFER -> "Chuyển khoản"
    EntryType.DEBT -> "Vay / Nợ"
}

/** Suy kiểu nhập từ giao dịch có sẵn khi mở để sửa. */
fun inferEntryType(transaction: Transaction, kind: CategoryKind?): EntryType = when {
    kind == null -> if (transaction.amount >= 0) EntryType.INCOME else EntryType.EXPENSE
    kind.isDebt -> EntryType.DEBT
    kind == CategoryKind.INCOME -> EntryType.INCOME
    kind == CategoryKind.ADJUSTMENT && transaction.amount > 0 -> EntryType.INCOME
    else -> EntryType.EXPENSE
}
