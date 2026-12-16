package vn.smartfinance.domain.finance

import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.Transaction
import kotlin.math.abs

/** Một giao dịch nợ và ảnh hưởng của nó lên vị thế: dương = người kia nợ thêm mình. */
data class DebtEntry(val transaction: Transaction, val kind: CategoryKind, val effect: Long)

/**
 * Một khoản vay/cho vay = các giao dịch cùng `linkedTransactionCode` (cột `__transaction__`).
 * Giao dịch không có mã được gom vào một khoản chung (`code = null`).
 */
data class DebtLoan(val code: String?, val entries: List<DebtEntry>) {
    /** Tiền gốc (Cho Vay dương / Đi Vay âm). */
    val principal: Long get() = entries.filter { it.kind == CategoryKind.LEND || it.kind == CategoryKind.BORROW }.sumOf { it.effect }

    /** Còn lại: dương = còn phải thu, âm = còn phải trả, 0 = đã tất toán. */
    val outstanding: Long get() = entries.sumOf { it.effect }

    val openedAt: Long get() = entries.minOf { it.transaction.timestamp }
    val lastActivityAt: Long get() = entries.maxOf { it.transaction.timestamp }

    /** Ví của giao dịch gốc — mặc định để ghi nhận trả nợ vào đúng ví đã chi/nhận. */
    val originWalletId: Long get() = entries.minBy { it.transaction.timestamp }.transaction.walletId
}

data class PersonDebt(
    /** Khoá đã chuẩn hoá (trim + lowercase), khớp `NetWorthCalculator.normalizePerson`. */
    val key: String,
    /** Cách viết gần nhất của tên. */
    val displayName: String,
    val loans: List<DebtLoan>,
) {
    val outstanding: Long get() = loans.sumOf { it.outstanding }
    val lastActivityAt: Long get() = loans.maxOf { it.lastActivityAt }
}

data class DebtSummary(val receivable: Long, val payable: Long)

/**
 * Gom giao dịch nợ theo `__person__` rồi theo mã khoản, cùng quy ước dấu với [NetWorthCalculator]:
 * ở ví thường vị thế = −amount (Cho Vay −500 ⇒ người kia nợ +500); ở tài khoản DEBT_BOOK vị thế = +amount.
 */
object DebtBookBuilder {

    fun build(
        transactions: List<Transaction>,
        categories: Map<Long, Category>,
        accountTypes: Map<Long, AccountType>,
    ): List<PersonDebt> =
        transactions
            .mapNotNull { tx -> toEntry(tx, categories[tx.categoryId]?.kind, accountTypes[tx.walletId]) }
            .groupBy { NetWorthCalculator.normalizePerson(it.transaction.personName) }
            .map { (key, entries) -> toPerson(key, entries) }
            .sortedWith(compareByDescending<PersonDebt> { it.outstanding != 0L }.thenByDescending { it.lastActivityAt })

    fun summarize(people: List<PersonDebt>): DebtSummary = DebtSummary(
        receivable = people.map { it.outstanding }.filter { it > 0 }.sum(),
        payable = -people.map { it.outstanding }.filter { it < 0 }.sum(),
    )

    private fun toEntry(tx: Transaction, kind: CategoryKind?, accountType: AccountType?): DebtEntry? {
        if (kind == null || !kind.isDebt || accountType == null) return null
        val effect = if (accountType == AccountType.DEBT_BOOK) tx.amount else -tx.amount
        return DebtEntry(tx, kind, effect)
    }

    private fun toPerson(key: String, entries: List<DebtEntry>): PersonDebt {
        val loans = entries
            .groupBy { it.transaction.linkedTransactionCode?.trim()?.takeIf(String::isNotEmpty) }
            .map { (code, items) -> DebtLoan(code, items.sortedBy { it.transaction.timestamp }) }
            .sortedWith(compareByDescending<DebtLoan> { abs(it.outstanding) > 0 }.thenByDescending { it.lastActivityAt })
        val latestName = entries.maxBy { it.transaction.timestamp }.transaction.personName?.trim()
        return PersonDebt(key, latestName?.takeIf(String::isNotEmpty) ?: UNKNOWN_PERSON, loans)
    }

    const val UNKNOWN_PERSON = "Không rõ đối tượng"
}
