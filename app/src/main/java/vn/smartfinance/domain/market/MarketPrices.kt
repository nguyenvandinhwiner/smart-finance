package vn.smartfinance.domain.market

import kotlinx.coroutines.flow.first
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.model.AssetClass
import vn.smartfinance.domain.model.Investment
import vn.smartfinance.domain.repository.InvestmentRepository
import javax.inject.Inject

/** Giá mới nhất (đồng / đơn vị) theo mã đã chuẩn hoá: cổ phiếu "FPT", crypto theo id CoinGecko "bitcoin". */
data class MarketQuotes(val stocks: Map<String, Long> = emptyMap(), val crypto: Map<String, Long> = emptyMap())

/** Nguồn giá thị trường (D42). Mã truyền vào đã được [MarketSymbols] kiểm tra. */
interface MarketPriceRepository {
    suspend fun latest(stocks: Set<String>, cryptoIds: Set<String>): AppResult<MarketQuotes>
}

/** Chuẩn hoá mã; trả null nếu không dùng được để tra giá (vd tên tự do "Cổ phiếu dài hạn"). */
object MarketSymbols {
    private val STOCK = Regex("[A-Z0-9]{3,10}")
    private val CRYPTO_ID = Regex("[a-z0-9]+(-[a-z0-9]+){0,6}")
    private val KNOWN_CRYPTO = mapOf(
        "BTC" to "bitcoin", "ETH" to "ethereum", "BNB" to "binancecoin", "SOL" to "solana", "XRP" to "ripple",
        "USDT" to "tether", "USDC" to "usd-coin", "ADA" to "cardano", "DOGE" to "dogecoin", "TON" to "the-open-network",
        "TRX" to "tron", "DOT" to "polkadot", "AVAX" to "avalanche-2", "LINK" to "chainlink", "LTC" to "litecoin",
        "MATIC" to "matic-network", "POL" to "polygon-ecosystem-token", "SHIB" to "shiba-inu", "SUI" to "sui",
    )

    fun stock(raw: String): String? = raw.trim().uppercase().takeIf(STOCK::matches)

    fun crypto(raw: String): String? {
        val text = raw.trim()
        KNOWN_CRYPTO[text.uppercase()]?.let { return it }
        return text.lowercase().replace(Regex("\\s+"), "-").takeIf { it.length <= MAX_ID && CRYPTO_ID.matches(it) }
    }

    /** Mã tra giá của một khoản đầu tư; Vàng/Tiết kiệm chưa có nguồn tự động ⇒ null. */
    fun of(investment: Investment): String? {
        val raw = investment.symbol?.takeIf(String::isNotBlank) ?: investment.name
        return when (investment.assetClass) {
            AssetClass.STOCK -> stock(raw)
            AssetClass.CRYPTO -> crypto(raw)
            AssetClass.GOLD, AssetClass.SAVING -> null
        }
    }

    private const val MAX_ID = 60
}

/** Kết quả một lần cập nhật: số khoản đã có giá mới / số khoản có mã nhưng không lấy được giá. */
data class PriceRefresh(val updated: Int, val missing: Int, val skipped: Boolean = false)

/**
 * Tự cập nhật giá Chứng khoán / Crypto. Không ép ([force] = false) thì bỏ qua nếu mọi khoản vừa cập nhật trong
 * [FRESH_MILLIS] (tránh gọi API liên tục khi mở màn hình). Lỗi mạng ⇒ giữ giá cũ.
 */
class RefreshMarketPricesUseCase @Inject constructor(
    private val investments: InvestmentRepository,
    private val prices: MarketPriceRepository,
) {
    suspend operator fun invoke(profileId: Long, now: Long, force: Boolean = false): AppResult<PriceRefresh> {
        val tracked = investments.observeInvestments(profileId).first().mapNotNull { inv -> MarketSymbols.of(inv)?.let { inv to it } }
        if (tracked.isEmpty()) return AppResult.Success(PriceRefresh(0, 0, skipped = true))
        if (!force && tracked.all { (inv, _) -> inv.priceAt?.let { now - it < FRESH_MILLIS } == true }) {
            return AppResult.Success(PriceRefresh(0, 0, skipped = true))
        }
        val stocks = tracked.filter { it.first.assetClass == AssetClass.STOCK }.map { it.second }.toSet()
        val cryptos = tracked.filter { it.first.assetClass == AssetClass.CRYPTO }.map { it.second }.toSet()
        val quotes = when (val r = prices.latest(stocks, cryptos)) {
            is AppResult.Success -> r.data
            is AppResult.Failure -> return r
        }
        val updates = tracked.mapNotNull { (inv, code) ->
            val price = if (inv.assetClass == AssetClass.STOCK) quotes.stocks[code] else quotes.crypto[code]
            price?.takeIf { it in 1..Money.MAX_AMOUNT }?.let { inv.id to it }
        }.toMap()
        if (updates.isEmpty()) return AppResult.Failure(AppError.Validation("Không tìm thấy giá cho các mã đang theo dõi"))
        return when (val saved = investments.updatePrices(profileId, updates, now)) {
            is AppResult.Success -> AppResult.Success(PriceRefresh(updates.size, tracked.size - updates.size))
            is AppResult.Failure -> saved
        }
    }

    companion object {
        const val FRESH_MILLIS = 15 * 60 * 1000L
    }
}
