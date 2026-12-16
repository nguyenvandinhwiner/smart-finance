package vn.smartfinance.domain.usecase

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.Transaction
import vn.smartfinance.domain.repository.AccountRepository
import vn.smartfinance.domain.repository.CategoryRepository
import vn.smartfinance.domain.repository.TransactionRepository
import javax.inject.Inject

/** Toàn bộ dữ liệu một hồ sơ cần cho tab Báo Cáo; tính toán do [vn.smartfinance.domain.finance.ReportCalculator]/[vn.smartfinance.domain.finance.TrendCalculator]. */
data class ReportSource(
    val transactions: List<Transaction>,
    val categories: List<Category>,
    val accounts: List<Account>,
    val netWorth: Long,
)

class ObserveReportSourceUseCase @Inject constructor(
    private val transactions: TransactionRepository,
    private val categories: CategoryRepository,
    private val accounts: AccountRepository,
    private val netWorth: CalculateNetWorthUseCase,
) {
    operator fun invoke(profileId: Long): Flow<ReportSource> = combine(
        transactions.observeTransactions(profileId, 0L, Long.MAX_VALUE),
        categories.observeCategories(profileId, includeHidden = true),
        accounts.observeAccounts(profileId),
        netWorth(profileId),
    ) { t, c, a, n -> ReportSource(t, c, a, n.total) }
}
