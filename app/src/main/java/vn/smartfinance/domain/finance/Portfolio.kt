package vn.smartfinance.domain.finance

import vn.smartfinance.domain.model.AssetClass
import vn.smartfinance.domain.model.Investment
import java.math.BigInteger
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

data class Holding(val investment: Investment, val value: Long) {
    val profit: Long get() = value - investment.costBasis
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
) {
    val invested: Long get() = holdings.sumOf { it.value }
    val costBasis: Long get() = holdings.sumOf { it.investment.costBasis }
    val total: Long get() = base.total + invested

    fun valueOf(assetClass: AssetClass): Long = holdings.filter { it.investment.assetClass == assetClass }.sumOf { it.value }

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

    /** Lãi đơn theo ngày thực gửi (dừng ở ngày đáo hạn); ngày gửi trong tương lai ⇒ chỉ có gốc. */
    fun savingValue(investment: Investment, today: LocalDate, zone: ZoneId): Long {
        val start = Instant.ofEpochMilli(investment.startAt).atZone(zone).toLocalDate()
        val end = if (investment.termMonths > 0) minOf(today, start.plusMonths(investment.termMonths.toLong())) else today
        val days = ChronoUnit.DAYS.between(start, end).coerceAtLeast(0)
        val interest = BigInteger.valueOf(investment.costBasis) * BigInteger.valueOf(investment.interestRateBps.toLong()) *
            BigInteger.valueOf(days) / BigInteger.valueOf(DAYS_PER_YEAR * BPS)
        return investment.costBasis + interest.toLong()
    }

    /** "0,5" / "1.25" / "100" ⇒ micro-đơn vị; tối đa 6 chữ số thập phân; sai định dạng ⇒ null. */
    fun parseQuantity(input: String): Long? {
        val text = input.trim().replace(" ", "")
        if (!QUANTITY.matches(text)) return null
        val parts = text.replace(',', '.').split('.')
        val whole = parts[0].ifEmpty { "0" }.toLongOrNull() ?: return null
        val fraction = parts.getOrNull(1).orEmpty().padEnd(DECIMALS, '0').toLongOrNull() ?: return null
        if (whole > Long.MAX_VALUE / QUANTITY_SCALE - 1) return null
        return whole * QUANTITY_SCALE + fraction
    }

    /** [grouped] = true để hiển thị (1.400,5); false cho ô nhập vì [parseQuantity] hiểu dấu chấm là phần thập phân. */
    fun formatQuantity(micros: Long, grouped: Boolean = false): String {
        val whole = (micros / QUANTITY_SCALE).toString().let { if (grouped) it.reversed().chunked(3).joinToString(".").reversed() else it }
        val fraction = (micros % QUANTITY_SCALE).toString().padStart(DECIMALS, '0').trimEnd('0')
        return if (fraction.isEmpty()) whole else "$whole,$fraction"
    }

    private const val DECIMALS = 6
    private val QUANTITY = Regex("""\d{0,12}([.,]\d{1,6})?""")
}
