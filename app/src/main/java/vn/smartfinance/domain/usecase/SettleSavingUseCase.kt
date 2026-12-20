package vn.smartfinance.domain.usecase

import kotlinx.coroutines.flow.first
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.finance.SavingMaturity
import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.repository.AccountRepository
import vn.smartfinance.domain.repository.CategoryRepository
import java.time.ZoneId
import javax.inject.Inject

/** Gửi tiếp kỳ mới: lãi suất/kỳ hạn mới; [interestToWallet] = rút phần lãi về ví thay vì nhập gốc. */
data class SavingRenewal(val rateBps: Int?, val termMonths: Int, val interestToWallet: Boolean)

/**
 * Tất toán sổ [saving] (số dư [balance]) với tiền lãi thực nhận [interest].
 * [renewal] null ⇒ rút hết gốc + lãi về [toWalletId] và lưu trữ sổ; khác null ⇒ tái tục kỳ mới.
 */
data class SavingSettlement(
    val saving: Account,
    val balance: Long,
    val interest: Long,
    val timestamp: Long,
    val renewal: SavingRenewal?,
    val toWalletId: Long?,
)

/**
 * Tất toán / tái tục sổ tiết kiệm (D76): lãi ghi thành khoản Thu "Lãi Suất" vào sổ (tính vào báo cáo thu nhập);
 * rút tiền = chuyển khoản nội bộ như Rút tiết kiệm (D49); tái tục = cập nhật lãi suất, kỳ hạn, ngày đáo hạn của sổ.
 */
class SettleSavingUseCase @Inject constructor(
    private val save: SaveTransactionUseCase,
    private val accounts: AccountRepository,
    private val categories: CategoryRepository,
) {
    suspend operator fun invoke(request: SavingSettlement, zone: ZoneId): AppResult<Unit> {
        validate(request)?.let { return invalid(it) }
        val saving = request.saving
        if (request.interest > 0) {
            val category = when (val c = categories.interestCategoryId(saving.profileId)) {
                is AppResult.Success -> c.data
                is AppResult.Failure -> return c
            }
            (save(interestIncome(saving, request.interest, request.timestamp, category)) as? AppResult.Failure)?.let { return it }
        }
        val renewal = request.renewal ?: return withdrawAll(request)
        if (renewal.interestToWallet && request.interest > 0) {
            (transfer(request, request.interest, "Rút lãi tiết kiệm: ${saving.name}") as? AppResult.Failure)?.let { return it }
        }
        val renewed = saving.copy(
            interestRateBps = renewal.rateBps,
            termMonths = renewal.termMonths,
            maturityAt = SavingMaturity.nextMaturity(request.timestamp, renewal.termMonths, zone),
        )
        return when (val r = accounts.save(renewed)) {
            is AppResult.Success -> AppResult.Success(Unit)
            is AppResult.Failure -> r
        }
    }

    private suspend fun withdrawAll(request: SavingSettlement): AppResult<Unit> {
        val total = request.balance + request.interest
        if (total > 0) (transfer(request, total, "Tất toán tiết kiệm: ${request.saving.name}") as? AppResult.Failure)?.let { return it }
        return accounts.setArchived(request.saving.profileId, request.saving.id, archived = true)
    }

    private suspend fun transfer(request: SavingSettlement, amount: Long, note: String): AppResult<Long> {
        val wallet = request.toWalletId ?: return invalid("Hãy chọn ví nhận")
        return save(
            TransactionDraft(
                profileId = request.saving.profileId, type = EntryType.TRANSFER, amount = amount, walletId = request.saving.id,
                toWalletId = wallet, timestamp = request.timestamp, note = note,
            ),
        )
    }

    private fun validate(request: SavingSettlement): String? {
        val renewal = request.renewal
        val needsWallet = renewal == null || (renewal.interestToWallet && request.interest > 0)
        return when {
            request.saving.type != AccountType.SAVING -> "Chỉ tất toán được sổ tiết kiệm"
            request.interest !in 0..Money.MAX_AMOUNT -> "Tiền lãi không hợp lệ"
            renewal != null && renewal.termMonths !in 1..MAX_TERM -> "Kỳ hạn mới 1–$MAX_TERM tháng"
            renewal != null && (renewal.rateBps ?: 0) !in 0..MAX_RATE_BPS -> "Lãi suất 0–50%/năm"
            needsWallet && (request.toWalletId == null || request.toWalletId == request.saving.id) -> "Hãy chọn ví nhận"
            else -> null
        }
    }

    private fun invalid(message: String) = AppResult.Failure(AppError.Validation(message))

    companion object {
        const val INTEREST_NAME = "Lãi Suất"

        /** Khoản Thu "Lãi Suất" [interest] ghi vào sổ [saving] — dùng chung khi tất toán và khi rút có lãi. */
        fun interestIncome(saving: Account, interest: Long, timestamp: Long, categoryId: Long) = TransactionDraft(
            profileId = saving.profileId, type = EntryType.INCOME, amount = interest, walletId = saving.id,
            timestamp = timestamp, categoryId = categoryId, note = "Lãi tiết kiệm: ${saving.name}",
        )
        private const val MAX_TERM = 600
        private const val MAX_RATE_BPS = 5_000
    }
}

/** Danh mục Thu "Lãi Suất" (có sẵn trong danh mục mặc định); tạo ở cấp cha nếu hồ sơ đã xoá/đổi tên. */
internal suspend fun CategoryRepository.interestCategoryId(profileId: Long): AppResult<Long> {
    val existing = observeCategories(profileId, includeHidden = true).first()
        .firstOrNull { it.kind == CategoryKind.INCOME && it.name.equals(SettleSavingUseCase.INTEREST_NAME, ignoreCase = true) }
    return existing?.let { AppResult.Success(it.id) } ?: save(
        Category(profileId = profileId, name = SettleSavingUseCase.INTEREST_NAME, kind = CategoryKind.INCOME, color = "#16A085", icon = "savings"),
    )
}
