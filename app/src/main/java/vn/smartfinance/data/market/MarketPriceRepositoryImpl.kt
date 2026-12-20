package vn.smartfinance.data.market

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.core.common.map
import vn.smartfinance.data.ai.AiHttp
import vn.smartfinance.domain.market.MarketPriceRepository
import vn.smartfinance.domain.market.MarketQuotes
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlin.math.roundToLong

/**
 * Giá thị trường từ API công khai, không cần key (D42). Chỉ gửi mã (FPT, bitcoin), không gửi số lượng hay số tiền.
 * - Cổ phiếu/ETF (HOSE, HNX, UPCoM): VPS datafeed (1 lệnh cho mọi mã, giá khớp trong phiên); mã thiếu ⇒ VNDirect finfo.
 * - Crypto: CoinGecko `simple/price` quy đổi thẳng sang VND.
 * Cả hai sàn chứng khoán là API không chính thức ⇒ mọi lỗi định dạng/mạng chỉ làm thiếu giá, không ném exception.
 */
class MarketPriceRepositoryImpl @Inject constructor(private val http: AiHttp) : MarketPriceRepository {

    override suspend fun latest(stocks: Set<String>, cryptoIds: Set<String>): AppResult<MarketQuotes> = coroutineScope {
        val stockJob = async { stockPrices(stocks) }
        val cryptoJob = async { cryptoPrices(cryptoIds) }
        val stockResult = stockJob.await()
        val cryptoResult = cryptoJob.await()
        val quotes = MarketQuotes(stockResult.valueOrEmpty(), cryptoResult.valueOrEmpty())
        // Có ít nhất một nguồn trả lời ⇒ thành công một phần; cả hai lỗi ⇒ trả lỗi đầu tiên.
        when {
            quotes.stocks.isNotEmpty() || quotes.crypto.isNotEmpty() -> AppResult.Success(quotes)
            stockResult is AppResult.Failure -> stockResult
            cryptoResult is AppResult.Failure -> cryptoResult
            else -> AppResult.Success(quotes)
        }
    }

    private suspend fun stockPrices(symbols: Set<String>): AppResult<Map<String, Long>> {
        if (symbols.isEmpty()) return AppResult.Success(emptyMap())
        val vps = http.get(VPS + symbols.joinToString(","), HEADERS).map(::parseVps)
        val found = vps.valueOrEmpty()
        val missing = symbols - found.keys
        if (missing.isEmpty()) return AppResult.Success(found)
        val since = LocalDate.now(VN).minusDays(LOOKBACK_DAYS)
        val url = "$VNDIRECT?sort=date&q=code:${missing.joinToString(",")}~date:gte:$since&size=${missing.size * LOOKBACK_DAYS}"
        val vnd = http.get(url, HEADERS).map(::parseVndirect)
        val merged = found + vnd.valueOrEmpty()
        return if (merged.isEmpty() && vps is AppResult.Failure) vps else AppResult.Success(merged)
    }

    private suspend fun cryptoPrices(ids: Set<String>): AppResult<Map<String, Long>> {
        if (ids.isEmpty()) return AppResult.Success(emptyMap())
        return http.get("$COINGECKO?ids=${ids.joinToString(",")}&vs_currencies=vnd", HEADERS).map(::parseCoinGecko)
    }

    internal companion object {
        private const val VPS = "https://bgapidatafeed.vps.com.vn/getliststockdata/"
        private const val VNDIRECT = "https://api-finfo.vndirect.com.vn/v4/stock_prices"
        private const val COINGECKO = "https://api.coingecko.com/api/v3/simple/price"
        private val HEADERS = mapOf("Accept" to "application/json", "User-Agent" to "Mozilla/5.0 (Android) SmartFinance")
        private val VN: ZoneId = ZoneId.of("Asia/Ho_Chi_Minh")
        private const val LOOKBACK_DAYS = 14L
        private const val THOUSAND = 1000.0
        private val JSON = Json { ignoreUnknownKeys = true }

        /** VPS: giá theo nghìn đồng ở `lastPrice`/`r` (tham chiếu), theo đồng ở `closePrice`. */
        fun parseVps(body: String): Map<String, Long> = array(body).mapNotNull { item ->
            val obj = item as? JsonObject ?: return@mapNotNull null
            val sym = obj.text("sym") ?: return@mapNotNull null
            val price = obj.number("lastPrice")?.takeIf { it > 0 }?.times(THOUSAND)
                ?: obj.number("closePrice")?.takeIf { it > 0 }
                ?: obj.number("r")?.takeIf { it > 0 }?.times(THOUSAND)
            price?.let { sym.uppercase() to it.roundToLong() }
        }.toMap()

        /** VNDirect: danh sách sắp theo ngày giảm dần, `close` theo nghìn đồng ⇒ lấy dòng mới nhất mỗi mã. */
        fun parseVndirect(body: String): Map<String, Long> {
            val data = (element(body) as? JsonObject)?.get("data") as? JsonArray ?: return emptyMap()
            val result = LinkedHashMap<String, Long>()
            data.forEach { item ->
                val obj = item as? JsonObject ?: return@forEach
                val code = obj.text("code")?.uppercase() ?: return@forEach
                val close = obj.number("close")?.takeIf { it > 0 } ?: return@forEach
                result.putIfAbsent(code, (close * THOUSAND).roundToLong())
            }
            return result
        }

        /** CoinGecko: `{"bitcoin":{"vnd":1149050216}}`. */
        fun parseCoinGecko(body: String): Map<String, Long> {
            val root = element(body) as? JsonObject ?: return emptyMap()
            return root.mapNotNull { (id, value) ->
                (value as? JsonObject)?.number("vnd")?.takeIf { it > 0 }?.let { id to it.roundToLong() }
            }.toMap()
        }

        private fun element(body: String): JsonElement? = try {
            JSON.parseToJsonElement(body)
        } catch (e: IllegalArgumentException) {
            null
        }

        private fun array(body: String): JsonArray = element(body) as? JsonArray ?: JsonArray(emptyList())

        private fun JsonObject.text(key: String): String? = (get(key) as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() && it != "null" }

        private fun JsonObject.number(key: String): Double? = text(key)?.toDoubleOrNull()?.takeIf { it.isFinite() }

        private fun <T> AppResult<Map<String, T>>.valueOrEmpty(): Map<String, T> = (this as? AppResult.Success)?.data.orEmpty()
    }
}
