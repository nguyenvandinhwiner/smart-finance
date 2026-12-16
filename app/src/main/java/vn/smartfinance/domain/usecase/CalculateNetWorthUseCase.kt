package vn.smartfinance.domain.usecase

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import vn.smartfinance.domain.finance.NetWorth
import vn.smartfinance.domain.finance.NetWorthCalculator
import vn.smartfinance.domain.repository.TransactionRepository
import javax.inject.Inject

/** Theo dõi Tổng Tài Sản Ròng của một hồ sơ, tự cập nhật khi giao dịch/tài khoản thay đổi. */
class CalculateNetWorthUseCase @Inject constructor(
    private val transactions: TransactionRepository,
) {
    operator fun invoke(profileId: Long): Flow<NetWorth> = combine(
        transactions.observeAccountBalances(profileId),
        transactions.observeDebtFlows(profileId),
    ) { balances, debtFlows -> NetWorthCalculator.calculate(balances, debtFlows) }
}
