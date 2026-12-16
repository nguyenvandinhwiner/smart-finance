package vn.smartfinance.domain.usecase

import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.ai.ResolvedEntry
import vn.smartfinance.domain.finance.DedupChecker
import vn.smartfinance.domain.finance.DedupKey
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.Transaction
import vn.smartfinance.domain.model.TransactionSource
import vn.smartfinance.domain.repository.TransactionRepository
import javax.inject.Inject

data class SaveAiEntriesResult(val saved: Int, val skippedDuplicates: Int)

/**
 * "Lưu tất cả" của thanh nhập AI: ghi mọi khoản trong MỘT DB transaction (nguồn `AI`).
 * Qua [DedupChecker]: khoản cùng ví + cùng số tiền đã có trong ±5 phút bị bỏ qua (chống bấm lưu 2 lần).
 * Khoản Cho Vay/Đi Vay được cấp mã `__transaction__` riêng; Cho Vay có `__type__ = 2` như dữ liệu gốc.
 */
class SaveAiEntriesUseCase @Inject constructor(private val transactions: TransactionRepository) {

    suspend operator fun invoke(profileId: Long, entries: List<ResolvedEntry>, now: Long = System.currentTimeMillis()): AppResult<SaveAiEntriesResult> {
        if (entries.isEmpty()) return AppResult.Failure(AppError.Validation("Chưa có khoản nào để lưu"))
        val nearby = when (val r = transactions.dedupKeysBetween(profileId, now - DedupChecker.WINDOW_MILLIS, now + DedupChecker.WINDOW_MILLIS)) {
            is AppResult.Success -> r.data
            is AppResult.Failure -> return r
        }
        val fresh = entries.withIndex().filterNot { (_, e) -> DedupChecker.isNearDuplicate(DedupKey(now, e.amount, e.walletId), nearby) }
        if (fresh.isEmpty()) return AppResult.Success(SaveAiEntriesResult(0, entries.size))
        val rows = fresh.map { (index, e) -> toTransaction(profileId, e, now, index) }
        return when (val r = transactions.addAll(rows)) {
            is AppResult.Success -> AppResult.Success(SaveAiEntriesResult(rows.size, entries.size - rows.size))
            is AppResult.Failure -> r
        }
    }

    private fun toTransaction(profileId: Long, e: ResolvedEntry, now: Long, index: Int): Transaction {
        val opensLoan = e.categoryKind == CategoryKind.LEND || e.categoryKind == CategoryKind.BORROW
        return Transaction(
            profileId = profileId, timestamp = now, amount = e.amount, walletId = e.walletId, categoryId = e.categoryId,
            note = e.note, personName = e.personName,
            linkedTransactionCode = if (opensLoan) (now + index).toString() else null,
            transactionType = SaveTransactionUseCase.LOAN_OPEN_TYPE.takeIf { e.categoryKind == CategoryKind.LEND },
            source = TransactionSource.AI,
            dedupHash = DedupChecker.hash(profileId, DedupKey(now, e.amount, e.walletId), TransactionSource.AI, index),
        )
    }
}
