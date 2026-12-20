package vn.smartfinance.domain.usecase

import kotlinx.coroutines.flow.first
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.finance.InvestmentHistory
import vn.smartfinance.domain.finance.InvestmentTrading
import vn.smartfinance.domain.finance.PortfolioCalculator
import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.domain.model.AssetClass
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.Investment
import vn.smartfinance.domain.model.Transaction
import vn.smartfinance.domain.repository.AccountRepository
import vn.smartfinance.domain.repository.CategoryRepository
import vn.smartfinance.domain.repository.InvestmentRepository
import vn.smartfinance.domain.repository.InvestmentTrade
import javax.inject.Inject

/** [amount] = tiền đồng về ví (bán lấy tiền) hoặc USDT micro nhận/chi (đổi coin); [profit] = lãi/lỗ đã chốt (chỉ khi về tiền đồng). */
data class TradeResult(val amount: Long, val profit: Long? = null)

/**
 * Bán tài sản và đổi crypto qua USDT (D78). Mỗi lệnh ghi nguyên khối qua [InvestmentRepository.applyTrade].
 * - Chứng khoán / Vàng / USDT ⇒ bán lấy tiền đồng về ví thanh toán (USDT: giá bán = tỉ giá).
 * - Coin khác ⇒ bán lấy USDT, mua bằng USDT; vốn chuyển theo tỷ lệ giữa coin và USDT.
 */
class TradeInvestmentUseCase @Inject constructor(
    private val investments: InvestmentRepository,
    private val accounts: AccountRepository,
    private val categories: CategoryRepository,
) {
    suspend fun sellForCash(holdingId: Long, profileId: Long, quantityMicros: Long, unitPrice: Long, walletId: Long, at: Long): AppResult<TradeResult> {
        val holding = find(profileId, holdingId) ?: return invalid("Không tìm thấy tài sản")
        if (holding.assetClass == AssetClass.SAVING) return invalid("Sổ tiết kiệm tất toán ở màn Tiết Kiệm")
        if (holding.assetClass == AssetClass.CRYPTO && !InvestmentTrading.isUsdt(holding)) return invalid("Coin bán ra USDT, sau đó bán USDT về ví")
        checkQuantity(holding, quantityMicros)?.let { return invalid(it) }
        if (unitPrice !in 1..Money.MAX_AMOUNT) return invalid(if (InvestmentTrading.isUsdt(holding)) "Nhập tỉ giá" else "Nhập giá bán")
        val wallet = accounts.observeAccounts(profileId).first().firstOrNull { it.id == walletId && it.type == AccountType.WALLET && !it.archived }
            ?: return invalid("Hãy chọn ví nhận tiền")
        val proceeds = PortfolioCalculator.marketValue(quantityMicros, unitPrice).takeIf { it in 1..Money.MAX_AMOUNT }
            ?: return invalid("Số tiền bán không hợp lệ")
        val category = when (val c = saleCategory(profileId)) {
            is AppResult.Success -> c.data
            is AppResult.Failure -> return c
        }
        val cut = InvestmentTrading.reduce(holding, quantityMicros, at)
        val cash = Transaction(
            profileId = profileId, timestamp = at, amount = proceeds, walletId = wallet.id, categoryId = category, excludeFromReport = true,
            note = "Bán ${PortfolioCalculator.formatQuantity(quantityMicros, grouped = true)} ${holding.name} (${holding.assetClass.label})",
        )
        val trade = InvestmentTrade(listOfNotNull(cut.remaining), listOfNotNull(holding.id.takeIf { cut.remaining == null }), cash)
        return investments.applyTrade(profileId, trade).toResult(TradeResult(proceeds, proceeds - cut.costRemoved))
    }

    suspend fun sellForUsdt(coinId: Long, profileId: Long, quantityMicros: Long, priceUsdtMicros: Long, at: Long): AppResult<TradeResult> {
        val all = investments.observeInvestments(profileId).first()
        val coin = all.firstOrNull { it.id == coinId } ?: return invalid("Không tìm thấy tài sản")
        if (coin.assetClass != AssetClass.CRYPTO || InvestmentTrading.isUsdt(coin)) return invalid("Chỉ đổi coin khác sang USDT")
        checkQuantity(coin, quantityMicros)?.let { return invalid(it) }
        if (priceUsdtMicros <= 0) return invalid("Nhập giá bán (USDT)")
        val received = InvestmentTrading.multiplyMicros(quantityMicros, priceUsdtMicros)?.takeIf { it > 0 } ?: return invalid("Số USDT nhận không hợp lệ")
        val cut = InvestmentTrading.reduce(coin, quantityMicros, at)
        val usdt = InvestmentTrading.add(all.firstOrNull(InvestmentTrading::isUsdt), usdtTemplate(profileId, at), received, cut.costRemoved, at)
            ?: return invalid("Số USDT quá lớn")
        val trade = InvestmentTrade(listOfNotNull(cut.remaining, usdt), listOfNotNull(coin.id.takeIf { cut.remaining == null }))
        return investments.applyTrade(profileId, trade).toResult(TradeResult(received))
    }

    /** Mua [coin] (tên/mã, id 0 hoặc khoản đang có) bằng USDT đang giữ; báo lỗi khi không đủ USDT. */
    suspend fun buyWithUsdt(coin: Investment, quantityMicros: Long, priceUsdtMicros: Long, at: Long): AppResult<TradeResult> {
        val profileId = coin.profileId
        if (coin.assetClass != AssetClass.CRYPTO || InvestmentTrading.isUsdt(coin)) return invalid("Mua USDT bằng tiền ví ở mục Thêm Crypto")
        if (coin.name.isBlank()) return invalid("Nhập tên coin")
        if (quantityMicros <= 0) return invalid("Nhập số lượng")
        if (priceUsdtMicros <= 0) return invalid("Nhập giá mua (USDT)")
        val all = investments.observeInvestments(profileId).first()
        val usdt = all.firstOrNull(InvestmentTrading::isUsdt) ?: return invalid("Chưa có USDT — hãy mua USDT trước")
        val spent = InvestmentTrading.multiplyMicros(quantityMicros, priceUsdtMicros)?.takeIf { it > 0 } ?: return invalid("Tổng tiền mua không hợp lệ")
        if (spent > usdt.quantityMicros) {
            return invalid("Không đủ USDT: cần ${PortfolioCalculator.formatQuantity(spent, grouped = true)}, còn ${PortfolioCalculator.formatQuantity(usdt.quantityMicros, grouped = true)}")
        }
        val cut = InvestmentTrading.reduce(usdt, spent, at)
        val template = coin.copy(name = coin.name.trim(), unitPrice = InvestmentTrading.vndPrice(priceUsdtMicros, usdt.unitPrice), priceAt = null)
        val existing = all.firstOrNull { it.id != usdt.id && InvestmentTrading.sameAsset(it, template) }
        val bought = InvestmentTrading.add(existing, template, quantityMicros, cut.costRemoved, at) ?: return invalid("Số lượng quá lớn")
        val trade = InvestmentTrade(listOfNotNull(cut.remaining, bought), listOfNotNull(usdt.id.takeIf { cut.remaining == null }))
        return investments.applyTrade(profileId, trade).toResult(TradeResult(spent))
    }

    /**
     * Xoá hẳn một khoản đầu tư (như xoá ví). [walletId] null ⇒ chỉ xoá; khác null ⇒ cùng lúc ghi +[refund] vào ví đó
     * (danh mục "Bán Đầu Tư", loại khỏi báo cáo) — xoá và hoàn tiền nguyên khối, lỗi thì không đổi gì.
     */
    suspend fun delete(holdingId: Long, profileId: Long, walletId: Long?, refund: Long, at: Long): AppResult<TradeResult> {
        val holding = find(profileId, holdingId) ?: return invalid("Không tìm thấy tài sản")
        if (walletId == null) return investments.applyTrade(profileId, InvestmentTrade(emptyList(), listOf(holding.id))).toResult(TradeResult(0))
        if (refund !in 1..Money.MAX_AMOUNT) return invalid("Nhập số tiền hoàn về ví")
        val wallet = accounts.observeAccounts(profileId).first().firstOrNull { it.id == walletId && it.type == AccountType.WALLET && !it.archived }
            ?: return invalid("Hãy chọn ví nhận tiền")
        val category = when (val c = saleCategory(profileId)) {
            is AppResult.Success -> c.data
            is AppResult.Failure -> return c
        }
        val cash = Transaction(
            profileId = profileId, timestamp = at, amount = refund, walletId = wallet.id, categoryId = category, excludeFromReport = true,
            note = "Xoá ${holding.name} (${holding.assetClass.label}) · hoàn về ví",
        )
        val trade = InvestmentTrade(emptyList(), listOf(holding.id), cash)
        return investments.applyTrade(profileId, trade).toResult(TradeResult(refund, refund - holding.costBasis))
    }

    private suspend fun find(profileId: Long, id: Long): Investment? = investments.observeInvestments(profileId).first().firstOrNull { it.id == id }

    private fun checkQuantity(holding: Investment, quantityMicros: Long): String? = when {
        quantityMicros <= 0 -> "Nhập số lượng bán"
        quantityMicros > holding.quantityMicros ->
            "Chỉ có ${PortfolioCalculator.formatQuantity(holding.quantityMicros, grouped = true)} ${holding.assetClass.unitLabel}"
        else -> null
    }

    private fun usdtTemplate(profileId: Long, at: Long) = Investment(
        profileId = profileId, assetClass = AssetClass.CRYPTO, name = InvestmentTrading.USDT, symbol = InvestmentTrading.USDT,
        costBasis = 0, startAt = at, updatedAt = at,
    )

    /** Danh mục "Bán Đầu Tư" (loại Điều chỉnh, loại khỏi báo cáo thu/chi) — đối xứng với "Mua Đầu Tư". */
    private suspend fun saleCategory(profileId: Long): AppResult<Long> {
        val existing = categories.observeCategories(profileId, includeHidden = true).first()
            .firstOrNull { it.kind == CategoryKind.ADJUSTMENT && it.name.equals(SALE_CATEGORY, ignoreCase = true) }
        return existing?.let { AppResult.Success(it.id) } ?: categories.save(
            Category(profileId = profileId, name = SALE_CATEGORY, kind = CategoryKind.ADJUSTMENT, color = "#27AE60", icon = "payments"),
        )
    }

    private fun AppResult<Unit>.toResult(value: TradeResult): AppResult<TradeResult> = when (this) {
        is AppResult.Success -> AppResult.Success(value)
        is AppResult.Failure -> this
    }

    private fun invalid(message: String) = AppResult.Failure(AppError.Validation(message))

    companion object {
        const val SALE_CATEGORY = InvestmentHistory.SELL_CATEGORY
    }
}
