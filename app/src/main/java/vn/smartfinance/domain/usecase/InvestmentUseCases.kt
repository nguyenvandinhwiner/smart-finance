package vn.smartfinance.domain.usecase

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.core.common.map
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.finance.PortfolioCalculator
import vn.smartfinance.domain.finance.PortfolioSummary
import vn.smartfinance.domain.finance.TransactionFilters
import vn.smartfinance.domain.market.MarketSymbols
import vn.smartfinance.domain.model.Investment
import vn.smartfinance.domain.repository.InvestmentRepository
import vn.smartfinance.domain.repository.InvestmentSnapshotRepository
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject

/** Danh mục đầu tư + Ví/Tiết Kiệm/Sổ Nợ ⇒ Tổng Tài Sản Ròng Toàn Diện và phân bổ tỷ trọng. */
class ObservePortfolioUseCase @Inject constructor(
    private val investments: InvestmentRepository,
    private val netWorth: CalculateNetWorthUseCase,
    private val snapshots: InvestmentSnapshotRepository,
) {
    operator fun invoke(profileId: Long, zone: ZoneId): Flow<PortfolioSummary> =
        combine(netWorth(profileId), investments.observeInvestments(profileId), snapshots.observeMonthEndValues(profileId)) { base, list, ends ->
            PortfolioCalculator.summarize(base, list, LocalDate.now(zone), zone).copy(monthEndValues = ends)
        }
}

/**
 * Chốt giá trị đầu tư của THÁNG HIỆN TẠI (D87): ghi đè mỗi khi danh mục/giá đổi, nên khi sang tháng mới, số của tháng cũ
 * giữ nguyên = giá trị lần cuối trong tháng đó. Chưa từng có đầu tư thì không ghi; bán hết thì ghi 0.
 */
class RecordInvestmentSnapshotUseCase @Inject constructor(private val snapshots: InvestmentSnapshotRepository) {
    suspend operator fun invoke(profileId: Long, summary: PortfolioSummary, zone: ZoneId, now: Long): AppResult<Unit> {
        if (summary.holdings.isEmpty() && summary.monthEndValues.isEmpty()) return AppResult.Success(Unit)
        val month = YearMonth.from(Instant.ofEpochMilli(now).atZone(zone))
        return snapshots.record(profileId, month, summary.invested, summary.costBasis, now)
    }
}

/**
 * Kết quả lưu: [mergedQuantity] khác null khi khoản mới được gộp vào khoản cùng mã đã có (tổng số lượng sau gộp);
 * [addedCost] = tiền vốn của lần mua này (0 khi chỉ sửa khoản có sẵn) — số tiền cần trừ ở ví nguồn.
 */
data class InvestmentSaved(val id: Long, val name: String, val mergedQuantity: Long? = null, val addedCost: Long = 0)

class SaveInvestmentUseCase @Inject constructor(private val investments: InvestmentRepository) {

    /**
     * Thêm mới một mã đã có (cùng lớp tài sản, cùng mã/tên) ⇒ gộp: cộng số lượng và tiền vốn, giá mua bình quân
     * tự tính lại — thay vì tạo dòng thứ hai giá 0 (lỗi cũ). Không nhập giá mua ⇒ lấy giá hiện tại làm giá vốn.
     */
    suspend operator fun invoke(investment: Investment): AppResult<InvestmentSaved> {
        validate(investment)?.let { return AppResult.Failure(AppError.Validation(it)) }
        val note = investment.note?.trim()?.takeIf(String::isNotEmpty)
        val symbol = investment.symbol?.trim()?.take(MAX_SYMBOL)?.takeIf(String::isNotEmpty)
        val clean = investment.copy(name = investment.name.trim(), note = note, symbol = symbol)
        val existing = if (clean.id == 0L && clean.assetClass.isMarket) findSame(clean) else null
        if (existing == null) {
            val withCost = clean.withDefaultCost(clean.unitPrice)
            val added = if (clean.id == 0L) withCost.costBasis else 0L
            return investments.save(withCost).map { InvestmentSaved(it, withCost.name, addedCost = added) }
        }
        val merged = merge(existing, clean) ?: return AppResult.Failure(AppError.Validation("Số lượng sau khi gộp quá lớn"))
        val added = merged.costBasis - existing.costBasis
        return investments.save(merged).map { InvestmentSaved(it, merged.name, merged.quantityMicros, added) }
    }

    private suspend fun findSame(candidate: Investment): Investment? {
        val key = sameKey(candidate)
        return investments.observeInvestments(candidate.profileId).first()
            .firstOrNull { it.assetClass == candidate.assetClass && sameKey(it) == key }
    }

    private fun merge(old: Investment, new: Investment): Investment? {
        if (new.quantityMicros > Long.MAX_VALUE - old.quantityMicros) return null
        val manualPrice = new.unitPrice.takeIf { it > 0 && new.priceAt == null }
        val price = manualPrice ?: old.unitPrice
        val cost = new.withDefaultCost(price).costBasis
        if (cost > Money.MAX_AMOUNT - old.costBasis) return null
        return old.copy(
            quantityMicros = old.quantityMicros + new.quantityMicros,
            costBasis = old.costBasis + cost,
            unitPrice = price,
            priceAt = if (manualPrice != null) null else old.priceAt,
            updatedAt = new.updatedAt,
        )
    }

    /** Không nhập giá mua ⇒ giá vốn = số lượng × giá hiện tại (nếu đã biết). */
    private fun Investment.withDefaultCost(price: Long): Investment =
        if (assetClass.isMarket && costBasis == 0L && price > 0) {
            copy(costBasis = PortfolioCalculator.marketValue(quantityMicros, price).coerceAtMost(Money.MAX_AMOUNT))
        } else this

    private fun sameKey(investment: Investment): String =
        MarketSymbols.of(investment) ?: TransactionFilters.normalize(investment.name)

    private fun validate(investment: Investment): String? {
        val name = investment.name.trim()
        return when {
            name.isEmpty() -> "Nhập tên tài sản"
            name.length > MAX_NAME -> "Tên tối đa $MAX_NAME ký tự"
            investment.costBasis !in 0..Money.MAX_AMOUNT -> "Giá mua không hợp lệ"
            investment.unitPrice !in 0..Money.MAX_AMOUNT -> "Giá không hợp lệ"
            investment.quantityMicros < 0 -> "Số lượng không hợp lệ"
            investment.assetClass.isMarket && investment.quantityMicros == 0L -> "Nhập số lượng"
            !investment.assetClass.isMarket && investment.costBasis == 0L -> "Nhập số tiền gửi"
            investment.interestRateBps !in 0..MAX_RATE_BPS -> "Lãi suất 0–50%/năm"
            investment.termMonths !in 0..MAX_TERM -> "Kỳ hạn 0–600 tháng"
            else -> null
        }
    }

    private companion object {
        const val MAX_NAME = 60
        const val MAX_SYMBOL = 60
        const val MAX_RATE_BPS = 5_000
        const val MAX_TERM = 600
    }
}
