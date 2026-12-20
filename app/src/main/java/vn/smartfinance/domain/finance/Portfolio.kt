package vn.smartfinance.domain.finance

import vn.smartfinance.domain.model.AssetClass
import vn.smartfinance.domain.model.Investment
import java.math.BigInteger
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit

data class Holding(val investment: Investment, val value: Long) {
    val profit: Long get() = value - investment.costBasis

    /** Tính được lãi/lỗ khi đã có vốn và (với tài sản thị trường) đã có giá; thiếu một trong hai thì lãi/lỗ vô nghĩa. */
    val hasProfit: Boolean
        get() = investment.costBasis > 0 && (!investment.assetClass.isMarket || investment.unitPrice > 0)
}

/** Lãi/lỗ cộng dồn của các khoản [Holding.hasProfit]; [percent] null khi chưa có vốn nào. */
data class ProfitSummary(val profit: Long, val cost: Long) {
    val percent: Double? get() = if (cost > 0) profit * 100.0 / cost else null

    operator fun plus(other: ProfitSummary) = ProfitSummary(profit + other.profit, cost + other.cost)

    companion object {
        fun of(holdings: List<Holding>): ProfitSummary = holdings.filter { it.hasProfit }
            .let { priced -> ProfitSummary(priced.sumOf { it.profit }, priced.sumOf { it.investment.costBasis }) }
    }
}

/** Nhóm hiển thị trong biểu đồ tròn phân bổ tài sản. */
enum class AllocationGroup(val label: String) {
    WALLETS("Tiền trong ví"),
    SAVINGS("Tiết kiệm"),
    RECEIVABLES("Cho vay"),
    STOCK("Chứng khoán"),
    GOLD("Vàng"),
    CRYPTO("Crypto"),
}

data class AllocationSlice(val group: AllocationGroup, val value: Long)

/** Tổng Tài Sản Ròng Toàn Diện = Ví + Tiết Kiệm + Cho Vay − Nợ (Sổ Nợ) + Danh mục đầu tư. */
data class PortfolioSummary(
    val base: NetWorth,
    val holdings: List<Holding>,
    /** Giá trị đầu tư đã chốt cuối các tháng (D87), cho lịch sử và báo cáo các tháng đã qua. */
    val monthEndValues: Map<YearMonth, Long> = emptyMap(),
) {
    val invested: Long get() = holdings.sumOf { it.value }
    val costBasis: Long get() = holdings.sumOf { it.investment.costBasis }
    val total: Long get() = base.total + invested

    /** Tổng tài sản (thẻ Tổng quan, D73): mọi nguồn tiền = Ví + Tiết kiệm + Cho vay + Đầu tư theo giá hiện tại; không trừ nợ. */
    val totalAssets: Long get() = base.wallets + base.savings + base.receivables + invested

    fun valueOf(assetClass: AssetClass): Long = holdings.filter { it.investment.assetClass == assetClass }.sumOf { it.value }

    /** Lãi/lỗ toàn danh mục, bỏ qua khoản chưa có giá/vốn (không coi giá trị 0 là lỗ toàn bộ). */
    val profit: ProfitSummary get() = ProfitSummary.of(holdings)

    fun profitOf(assetClass: AssetClass): ProfitSummary = ProfitSummary.of(holdings.filter { it.investment.assetClass == assetClass })

    /** Lát dương, lớn trước; khoản nợ phải trả không phải tài sản nên không thành lát. */
    val slices: List<AllocationSlice>
        get() = listOf(
            AllocationSlice(AllocationGroup.WALLETS, base.wallets),
            AllocationSlice(AllocationGroup.SAVINGS, base.savings + valueOf(AssetClass.SAVING)),
            AllocationSlice(AllocationGroup.RECEIVABLES, base.receivables),
            AllocationSlice(AllocationGroup.STOCK, valueOf(AssetClass.STOCK)),
            AllocationSlice(AllocationGroup.GOLD, valueOf(AssetClass.GOLD)),
            AllocationSlice(AllocationGroup.CRYPTO, valueOf(AssetClass.CRYPTO)),
        ).filter { it.value > 0 }.sortedByDescending { it.value }
}

object PortfolioCalculator {
    const val QUANTITY_SCALE = 1_000_000L
    private const val DAYS_PER_YEAR = 365L
    private const val BPS = 10_000L

    fun summarize(base: NetWorth, investments: List<Investment>, today: LocalDate, zone: ZoneId) =
        PortfolioSummary(base, investments.map { Holding(it, value(it, today, zone)) }.sortedByDescending { it.value })

    fun value(investment: Investment, today: LocalDate, zone: ZoneId): Long =
        if (investment.assetClass.isMarket) marketValue(investment.quantityMicros, investment.unitPrice)
        else savingValue(investment, today, zone)

    /** Số lượng × giá, tính bằng BigInteger để không tràn Long; kết quả vượt Long ⇒ chặn ở Long.MAX_VALUE. */
    fun marketValue(quantityMicros: Long, unitPrice: Long): Long {
        if (quantityMicros <= 0 || unitPrice <= 0) return 0
        val value = BigInteger.valueOf(quantityMicros) * BigInteger.valueOf(unitPrice) / BigInteger.valueOf(QUANTITY_SCALE)
        return if (value.bitLength() < Long.SIZE_BITS) value.toLong() else Long.MAX_VALUE
    }

    /** Giá mua bình quân / 1 đơn vị = vốn ÷ số lượng; 0 nếu chưa có vốn hoặc số lượng. */
    fun averagePrice(investment: Investment): Long {
        if (investment.costBasis <= 0 || investment.quantityMicros <= 0) return 0
        return (BigInteger.valueOf(investment.costBasis) * BigInteger.valueOf(QUANTITY_SCALE) / BigInteger.valueOf(investment.quantityMicros))
            .min(BigInteger.valueOf(Long.MAX_VALUE)).toLong()
    }

    /** Lãi đơn theo ngày thực gửi (dừng ở ngày đáo hạn); ngày gửi trong tương lai ⇒ chỉ có gốc. */
    fun savingValue(investment: Investment, today: LocalDate, zone: ZoneId): Long {
        val start = Instant.ofEpochMilli(investment.startAt).atZone(zone).toLocalDate()
        val end = if (investment.termMonths > 0) minOf(today, start.plusMonths(investment.termMonths.toLong())) else today
        val days = ChronoUnit.DAYS.between(start, end).coerceAtLeast(0)
        val interest = BigInteger.valueOf(investment.costBasis) * BigInteger.valueOf(investment.interestRateBps.toLong()) *
            BigInteger.valueOf(days) / BigInteger.valueOf(DAYS_PER_YEAR * BPS)
        return investment.costBasis + interest.toLong()
    }

    /**
     * Số thực dương: "0,5" / "1.25" / "0.00012345" / "100" ⇒ micro-đơn vị (6 chữ số lẻ).
     * Nhận tới 10 chữ số lẻ (crypto hay có 8) và làm tròn về 6; sai định dạng ⇒ null.
     */
    fun parseQuantity(input: String): Long? {
        val text = input.trim().replace(" ", "")
        if (!QUANTITY.matches(text)) return null
        val parts = text.replace(',', '.').split('.')
        val whole = parts[0].ifEmpty { "0" }.toLongOrNull() ?: return null
        val digits = parts.getOrNull(1).orEmpty()
        val kept = digits.take(DECIMALS).padEnd(DECIMALS, '0').toLongOrNull() ?: return null
        val roundUp = digits.length > DECIMALS && digits[DECIMALS] >= '5'
        if (whole > Long.MAX_VALUE / QUANTITY_SCALE - 2) return null
        return whole * QUANTITY_SCALE + kept + (if (roundUp) 1 else 0)
    }

    /** [grouped] = true để hiển thị (1.400,5); false cho ô nhập vì [parseQuantity] hiểu dấu chấm là phần thập phân. */
    fun formatQuantity(micros: Long, grouped: Boolean = false): String {
        val whole = (micros / QUANTITY_SCALE).toString().let { if (grouped) it.reversed().chunked(3).joinToString(".").reversed() else it }
        val fraction = (micros % QUANTITY_SCALE).toString().padStart(DECIMALS, '0').trimEnd('0')
        return if (fraction.isEmpty()) whole else "$whole,$fraction"
    }

    private const val DECIMALS = 6
    private val QUANTITY = Regex("""\d{0,12}([.,]\d{1,10})?""")
}
