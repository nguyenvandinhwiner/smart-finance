package vn.smartfinance.domain.usecase

import kotlinx.coroutines.flow.first
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.finance.PersonDebt
import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.Transaction
import vn.smartfinance.domain.repository.AccountRepository
import vn.smartfinance.domain.repository.CategoryRepository
import vn.smartfinance.domain.repository.TransactionRepository
import javax.inject.Inject

/** Quy tắc chọn loại giao dịch khi hiệu chỉnh số nợ của một người (thuần Kotlin, test trên JVM). */
object BalanceAdjustment {
    const val CATEGORY_NAME = "Điều Chỉnh Số Dư"
    const val NOTE = "Điều chỉnh số dư"

    /**
     * Vị thế ký hiệu như Sổ Nợ: dương = người kia nợ mình, âm = mình nợ họ.
     * Phía phải thu: tăng ⇒ Cho Vay, giảm ⇒ Thu Nợ. Phía phải trả: nợ thêm ⇒ Đi Vay, bớt ⇒ Trả Nợ.
     */
    fun debtKind(current: Long, target: Long): CategoryKind {
        val receivableSide = target > 0 || (target == 0L && current > 0)
        val delta = target - current
        return when {
            receivableSide -> if (delta > 0) CategoryKind.LEND else CategoryKind.COLLECT_DEBT
            else -> if (delta < 0) CategoryKind.BORROW else CategoryKind.REPAY_DEBT
        }
    }

    /** Gắn vào khoản đang mở gần nhất (hoặc khoản gần nhất) để "Ghi nhận trả nợ" sau đó khớp số mới. */
    fun loanCode(person: PersonDebt): String? =
        (person.loans.filter { it.outstanding != 0L }.ifEmpty { person.loans }).maxByOrNull { it.lastActivityAt }?.code
}

/**
 * Hiệu chỉnh số dư ví/sổ tiết kiệm và số nợ của một người về con số người dùng nhập.
 * Ghi một giao dịch chênh lệch (loại khỏi báo cáo thu/chi) để lịch sử vẫn khớp và Excel xuất/nhập lại được.
 * Số nợ ghi vào tài khoản Sổ Nợ (DEBT_BOOK) để không làm đổi tiền trong ví thật.
 */
class AdjustBalanceUseCase @Inject constructor(
    private val transactions: TransactionRepository,
    private val categories: CategoryRepository,
    private val accounts: AccountRepository,
) {
    /** Trả về chênh lệch đã ghi (mới − cũ). */
    suspend fun account(account: Account, current: Long, target: Long, timestamp: Long): AppResult<Long> {
        if (account.type == AccountType.DEBT_BOOK) return invalid("Sổ nợ hiệu chỉnh theo từng người ở màn Sổ Nợ")
        val delta = target - current
        if (delta == 0L) return invalid("Số dư mới bằng số dư hiện tại")
        val category = when (val found = adjustmentCategory(account.profileId)) {
            is AppResult.Success -> found.data
            is AppResult.Failure -> return found
        }
        val tx = Transaction(
            profileId = account.profileId, timestamp = timestamp, amount = delta, walletId = account.id,
            categoryId = category, excludeFromReport = true, note = BalanceAdjustment.NOTE,
        )
        return record(tx, delta)
    }

    /** [target] theo quy ước Sổ Nợ: dương = còn phải thu, âm = còn phải trả, 0 = tất toán. */
    suspend fun person(profileId: Long, person: PersonDebt, target: Long, timestamp: Long): AppResult<Long> {
        val delta = target - person.outstanding
        if (delta == 0L) return invalid("Số nợ mới bằng số hiện tại")
        val kind = BalanceAdjustment.debtKind(person.outstanding, target)
        val all = categories.observeCategories(profileId, includeHidden = true).first()
        val category = all.filter { it.kind == kind }.minByOrNull { if (it.hidden) 1 else 0 }
            ?: return invalid("Chưa có danh mục Vay & Nợ phù hợp để ghi điều chỉnh")
        val book = when (val found = debtBook(profileId)) {
            is AppResult.Success -> found.data
            is AppResult.Failure -> return found
        }
        val tx = Transaction(
            profileId = profileId, timestamp = timestamp, amount = delta, walletId = book, categoryId = category.id,
            excludeFromReport = true, note = BalanceAdjustment.NOTE, linkedTransactionCode = BalanceAdjustment.loanCode(person),
            personName = person.displayName.takeIf { person.key.isNotEmpty() },
        )
        return record(tx, delta)
    }

    private suspend fun record(tx: Transaction, delta: Long): AppResult<Long> = when (val saved = transactions.add(tx)) {
        is AppResult.Success -> AppResult.Success(delta)
        is AppResult.Failure -> saved
    }

    private suspend fun adjustmentCategory(profileId: Long): AppResult<Long> {
        val existing = categories.observeCategories(profileId, includeHidden = true).first()
            .firstOrNull { it.kind == CategoryKind.ADJUSTMENT && it.name.equals(BalanceAdjustment.CATEGORY_NAME, ignoreCase = true) }
        return existing?.let { AppResult.Success(it.id) } ?: categories.save(
            Category(profileId = profileId, name = BalanceAdjustment.CATEGORY_NAME, kind = CategoryKind.ADJUSTMENT, color = "#7F8C8D", icon = "tune"),
        )
    }

    /** Tài khoản Sổ Nợ đang dùng; chưa có thì tạo. */
    private suspend fun debtBook(profileId: Long): AppResult<Long> {
        val existing = accounts.observeAccounts(profileId).first().firstOrNull { it.type == AccountType.DEBT_BOOK && !it.archived }
        return existing?.let { AppResult.Success(it.id) }
            ?: accounts.save(Account(profileId = profileId, name = DEBT_BOOK_NAME, type = AccountType.DEBT_BOOK))
    }

    private fun invalid(message: String) = AppResult.Failure(AppError.Validation(message))

    companion object {
        const val DEBT_BOOK_NAME = "Sổ Nợ"
    }
}
