package vn.smartfinance.domain.usecase

import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.finance.PersonDebt
import vn.smartfinance.domain.model.Transaction
import vn.smartfinance.domain.repository.TransactionRepository
import javax.inject.Inject

/**
 * Xoá một đối tượng khỏi Sổ Nợ = xoá mọi giao dịch nợ ghi tên họ (Cho Vay/Thu Nợ/Đi Vay/Trả Nợ, cả hiệu chỉnh).
 * Số dư ví tính lại như chưa từng có các giao dịch đó. Trả về danh sách đã xoá để [restore] (Hoàn tác).
 */
class DeletePersonDebtUseCase @Inject constructor(private val transactions: TransactionRepository) {

    suspend operator fun invoke(profileId: Long, person: PersonDebt): AppResult<List<Transaction>> {
        val removed = person.loans.flatMap { loan -> loan.entries.map { it.transaction } }
            .filter { it.profileId == profileId }
            .distinctBy { it.id }
        return when (val result = transactions.deleteAll(profileId, removed.map { it.id })) {
            is AppResult.Success -> AppResult.Success(removed)
            is AppResult.Failure -> result
        }
    }

    /** Ghi lại đúng các giao dịch vừa xoá (id mới, nội dung giữ nguyên). */
    suspend fun restore(removed: List<Transaction>): AppResult<Unit> = when (val result = transactions.addAll(removed)) {
        is AppResult.Success -> AppResult.Success(Unit)
        is AppResult.Failure -> result
    }
}
