package vn.smartfinance.domain.usecase

import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.domain.repository.AccountRepository
import vn.smartfinance.domain.repository.CategoryRepository
import javax.inject.Inject

/**
 * Yêu cầu rút tiền từ một sổ Tiết Kiệm về ví thanh toán.
 * [amount] null ⇒ rút toàn bộ [balance]; [interest] = tiền lãi nhận kèm (ghi Thu "Lãi Suất", về ví cùng gốc);
 * [archiveWhenEmpty] chỉ có tác dụng khi rút hết.
 */
data class SavingWithdrawal(
    val saving: Account,
    val balance: Long,
    val toWalletId: Long,
    val amount: Long?,
    val timestamp: Long,
    val archiveWhenEmpty: Boolean = false,
    val interest: Long = 0,
)

/**
 * Rút một phần hoặc toàn bộ sổ Tiết Kiệm = chuyển khoản nội bộ (−sổ, +ví), loại khỏi báo cáo.
 * Có lãi ⇒ ghi khoản Thu "Lãi Suất" vào sổ trước (tính vào thu nhập) rồi chuyển gốc + lãi về ví.
 * Rút hết và [SavingWithdrawal.archiveWhenEmpty] ⇒ lưu trữ sổ (ẩn khỏi danh sách, giữ lịch sử).
 */
class WithdrawSavingUseCase @Inject constructor(
    private val save: SaveTransactionUseCase,
    private val accounts: AccountRepository,
    private val categories: CategoryRepository,
) {
    suspend operator fun invoke(request: SavingWithdrawal): AppResult<Unit> {
        val amount = request.amount ?: request.balance
        validate(request, amount)?.let { return AppResult.Failure(AppError.Validation(it)) }
        val all = amount == request.balance
        if (request.interest > 0) {
            val category = when (val c = categories.interestCategoryId(request.saving.profileId)) {
                is AppResult.Success -> c.data
                is AppResult.Failure -> return c
            }
            val income = SettleSavingUseCase.interestIncome(request.saving, request.interest, request.timestamp, category)
            (save(income) as? AppResult.Failure)?.let { return it }
        }
        val draft = TransactionDraft(
            profileId = request.saving.profileId,
            type = EntryType.TRANSFER,
            amount = amount + request.interest,
            walletId = request.saving.id,
            toWalletId = request.toWalletId,
            timestamp = request.timestamp,
            note = "${if (all) "Rút toàn bộ" else "Rút"} tiết kiệm: ${request.saving.name}",
        )
        val saved = save(draft)
        if (saved is AppResult.Failure) return saved
        if (!all || !request.archiveWhenEmpty) return AppResult.Success(Unit)
        return accounts.setArchived(request.saving.profileId, request.saving.id, archived = true)
    }

    private fun validate(request: SavingWithdrawal, amount: Long): String? = when {
        request.saving.type != AccountType.SAVING -> "Chỉ rút được từ sổ tiết kiệm"
        request.balance <= 0 -> "Sổ \"${request.saving.name}\" không còn tiền để rút"
        amount <= 0 -> "Số tiền rút phải lớn hơn 0"
        amount > request.balance -> "Số tiền rút vượt số dư (${Money.format(request.balance)})"
        request.interest !in 0..Money.MAX_AMOUNT -> "Tiền lãi không hợp lệ"
        request.toWalletId == request.saving.id -> "Hãy chọn ví nhận"
        else -> null
    }
}
