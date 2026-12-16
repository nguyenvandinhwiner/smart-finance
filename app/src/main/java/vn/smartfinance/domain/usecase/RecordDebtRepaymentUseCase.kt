package vn.smartfinance.domain.usecase

import kotlinx.coroutines.flow.first
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.finance.DebtLoan
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.Transaction
import vn.smartfinance.domain.repository.CategoryRepository
import vn.smartfinance.domain.repository.TransactionRepository
import javax.inject.Inject

/**
 * Nút "Ghi nhận trả nợ" ở Sổ Nợ: tạo giao dịch Thu Nợ (khoản đang phải thu) hoặc Trả Nợ (khoản đang phải trả)
 * gắn đúng `linkedTransactionCode` và `personName` của khoản để Sổ Nợ/Excel nối lại được.
 */
class RecordDebtRepaymentUseCase @Inject constructor(
    private val transactions: TransactionRepository,
    private val categories: CategoryRepository,
) {
    suspend operator fun invoke(
        profileId: Long,
        /** null khi khoản không ghi tên người (nhóm "Không rõ đối tượng"). */
        personName: String?,
        loan: DebtLoan,
        amount: Long,
        walletId: Long,
        timestamp: Long,
        note: String? = null,
    ): AppResult<Long> {
        val outstanding = loan.outstanding
        val error = when {
            outstanding == 0L -> "Khoản này đã tất toán"
            amount <= 0 -> "Số tiền phải lớn hơn 0"
            amount > kotlin.math.abs(outstanding) -> "Số tiền vượt quá số còn lại của khoản"
            else -> null
        }
        if (error != null) return AppResult.Failure(AppError.Validation(error))

        val receivable = outstanding > 0
        val kind = if (receivable) CategoryKind.COLLECT_DEBT else CategoryKind.REPAY_DEBT
        val candidates = categories.observeCategories(profileId, includeHidden = true).first().filter { it.kind == kind }
        val category = candidates.firstOrNull { it.parentId != null } ?: candidates.firstOrNull()
            ?: return AppResult.Failure(AppError.Validation(if (receivable) "Chưa có danh mục Thu Nợ" else "Chưa có danh mục Trả Nợ"))

        return transactions.add(
            Transaction(
                profileId = profileId,
                timestamp = timestamp,
                // Thu Nợ: tiền vào ví (+); Trả Nợ: tiền ra khỏi ví (−).
                amount = if (receivable) amount else -amount,
                walletId = walletId,
                categoryId = category.id,
                note = note?.trim()?.takeIf(String::isNotEmpty),
                linkedTransactionCode = loan.code,
                personName = personName?.trim()?.takeIf(String::isNotEmpty),
            ),
        )
    }
}
