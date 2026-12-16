package vn.smartfinance.domain.usecase

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.finance.PortfolioCalculator
import vn.smartfinance.domain.finance.PortfolioSummary
import vn.smartfinance.domain.model.Investment
import vn.smartfinance.domain.repository.InvestmentRepository
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

/** Danh mục đầu tư + Ví/Tiết Kiệm/Sổ Nợ ⇒ Tổng Tài Sản Ròng Toàn Diện và phân bổ tỷ trọng. */
class ObservePortfolioUseCase @Inject constructor(
    private val investments: InvestmentRepository,
    private val netWorth: CalculateNetWorthUseCase,
) {
    operator fun invoke(profileId: Long, zone: ZoneId): Flow<PortfolioSummary> =
        combine(netWorth(profileId), investments.observeInvestments(profileId)) { base, list ->
            PortfolioCalculator.summarize(base, list, LocalDate.now(zone), zone)
        }
}

class SaveInvestmentUseCase @Inject constructor(private val investments: InvestmentRepository) {

    suspend operator fun invoke(investment: Investment): AppResult<Long> {
        val name = investment.name.trim()
        val reason = when {
            name.isEmpty() -> "Nhập tên tài sản"
            name.length > MAX_NAME -> "Tên tối đa $MAX_NAME ký tự"
            investment.costBasis !in 0..Money.MAX_AMOUNT -> "Số vốn không hợp lệ"
            investment.unitPrice !in 0..Money.MAX_AMOUNT -> "Giá không hợp lệ"
            investment.quantityMicros < 0 -> "Số lượng không hợp lệ"
            investment.assetClass.isMarket && investment.quantityMicros == 0L -> "Nhập số lượng"
            !investment.assetClass.isMarket && investment.costBasis == 0L -> "Nhập số tiền gửi"
            investment.interestRateBps !in 0..MAX_RATE_BPS -> "Lãi suất 0–50%/năm"
            investment.termMonths !in 0..MAX_TERM -> "Kỳ hạn 0–600 tháng"
            else -> null
        }
        if (reason != null) return AppResult.Failure(AppError.Validation(reason))
        return investments.save(investment.copy(name = name, note = investment.note?.trim()?.takeIf(String::isNotEmpty)))
    }

    private companion object {
        const val MAX_NAME = 60
        const val MAX_RATE_BPS = 5_000
        const val MAX_TERM = 600
    }
}
