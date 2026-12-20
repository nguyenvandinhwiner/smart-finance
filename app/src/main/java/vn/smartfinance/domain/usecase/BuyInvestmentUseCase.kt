package vn.smartfinance.domain.usecase

import kotlinx.coroutines.flow.first
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.finance.InvestmentHistory
import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.Investment
import vn.smartfinance.domain.model.Transaction
import vn.smartfinance.domain.repository.AccountRepository
import vn.smartfinance.domain.repository.CategoryRepository
import vn.smartfinance.domain.repository.TransactionRepository
import javax.inject.Inject

/**
 * Thêm chứng khoán/vàng/crypto và trừ tiền mua ở ví nguồn (D67): lưu tài sản qua [SaveInvestmentUseCase] rồi ghi
 * một giao dịch −vốn ở ví, danh mục "Mua Đầu Tư" (loại Điều chỉnh), loại khỏi báo cáo thu/chi.
 * [fundingWalletId] null ⇒ tài sản có sẵn, không trừ ví nào.
 */
class BuyInvestmentUseCase @Inject constructor(
    private val saveInvestment: SaveInvestmentUseCase,
    private val accounts: AccountRepository,
    private val transactions: TransactionRepository,
    private val categories: CategoryRepository,
) {
    suspend operator fun invoke(investment: Investment, fundingWalletId: Long?, timestamp: Long): AppResult<InvestmentSaved> {
        if (fundingWalletId != null) {
            val wallet = accounts.observeAccounts(investment.profileId).first().firstOrNull { it.id == fundingWalletId }
            if (wallet == null || wallet.type == AccountType.DEBT_BOOK) return invalid("Hãy chọn ví trả tiền mua")
        }
        val saved = when (val r = saveInvestment(investment)) {
            is AppResult.Success -> r.data
            is AppResult.Failure -> return r
        }
        if (fundingWalletId == null || saved.addedCost <= 0) return AppResult.Success(saved)
        val category = when (val c = purchaseCategory(investment.profileId)) {
            is AppResult.Success -> c.data
            is AppResult.Failure -> return c
        }
        val tx = Transaction(
            profileId = investment.profileId, timestamp = timestamp, amount = -saved.addedCost, walletId = fundingWalletId,
            categoryId = category, excludeFromReport = true, note = "Mua ${saved.name} (${investment.assetClass.label})",
        )
        return when (val r = transactions.add(tx)) {
            is AppResult.Success -> AppResult.Success(saved)
            is AppResult.Failure -> invalid("Đã lưu tài sản nhưng chưa trừ được tiền ví — hãy ghi một khoản chi")
        }
    }

    private suspend fun purchaseCategory(profileId: Long): AppResult<Long> {
        val existing = categories.observeCategories(profileId, includeHidden = true).first()
            .firstOrNull { it.kind == CategoryKind.ADJUSTMENT && it.name.equals(CATEGORY_NAME, ignoreCase = true) }
        return existing?.let { AppResult.Success(it.id) } ?: categories.save(
            Category(profileId = profileId, name = CATEGORY_NAME, kind = CategoryKind.ADJUSTMENT, color = "#2E86C1", icon = "trending_up"),
        )
    }

    private fun invalid(message: String) = AppResult.Failure(AppError.Validation(message))

    companion object {
        const val CATEGORY_NAME = InvestmentHistory.BUY_CATEGORY
    }
}
