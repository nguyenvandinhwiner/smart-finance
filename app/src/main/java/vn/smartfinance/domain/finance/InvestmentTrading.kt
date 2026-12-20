package vn.smartfinance.domain.finance

import vn.smartfinance.domain.finance.PortfolioCalculator.QUANTITY_SCALE
import vn.smartfinance.domain.market.MarketSymbols
import vn.smartfinance.domain.model.AssetClass
import vn.smartfinance.domain.model.Investment
import java.math.BigInteger

/** Phần tài sản còn lại sau khi bớt đi một lượng; [remaining] null = đã bán hết (xoá khoản). */
data class Reduction(val remaining: Investment?, val costRemoved: Long)

/**
 * Phép tính mua/bán/hoán đổi tài sản (D78), Kotlin thuần:
 * - Giá vốn theo bình quân: bán x% số lượng ⇒ bớt x% vốn.
 * - Đổi coin ↔ USDT: chuyển nguyên phần vốn sang tài sản nhận, nên lãi/lỗ chỉ "chốt" khi bán ra tiền đồng.
 * - Giá tính bằng USDT dùng micro-đơn vị như số lượng (97.123,45 USDT = 97_123_450_000).
 */
object InvestmentTrading {
    const val USDT = "USDT"

    fun isUsdt(investment: Investment): Boolean =
        investment.assetClass == AssetClass.CRYPTO && MarketSymbols.of(investment) == MarketSymbols.crypto(USDT)

    /** Cùng một tài sản (cùng lớp, cùng mã tra giá hoặc cùng tên chuẩn hoá). */
    fun sameAsset(a: Investment, b: Investment): Boolean = a.assetClass == b.assetClass && key(a) == key(b)

    fun key(investment: Investment): String = MarketSymbols.of(investment) ?: TransactionFilters.normalize(investment.name)

    /** Số lượng × giá (cả hai dạng micro) ⇒ micro-đơn vị; vượt Long ⇒ null. */
    fun multiplyMicros(quantityMicros: Long, priceMicros: Long): Long? {
        val v = BigInteger.valueOf(quantityMicros) * BigInteger.valueOf(priceMicros) / BigInteger.valueOf(QUANTITY_SCALE)
        return v.takeIf { it.bitLength() < Long.SIZE_BITS }?.toLong()
    }

    /** Vốn ứng với [quantityMicros] của khoản [from]; khoản chưa có vốn (tài sản có sẵn) ⇒ lấy theo giá hiện tại. */
    fun costOf(from: Investment, quantityMicros: Long): Long {
        if (from.quantityMicros <= 0 || quantityMicros <= 0) return 0
        if (quantityMicros >= from.quantityMicros && from.costBasis > 0) return from.costBasis
        if (from.costBasis <= 0) return PortfolioCalculator.marketValue(quantityMicros, from.unitPrice)
        return (BigInteger.valueOf(from.costBasis) * BigInteger.valueOf(quantityMicros) / BigInteger.valueOf(from.quantityMicros)).toLong()
    }

    /** Bớt [quantityMicros] khỏi [from] (≤ số đang có), vốn bớt theo tỷ lệ; hết số lượng ⇒ [Reduction.remaining] null. */
    fun reduce(from: Investment, quantityMicros: Long, at: Long): Reduction {
        require(quantityMicros in 1..from.quantityMicros) { "quantity out of range" }
        val cost = costOf(from, quantityMicros).coerceAtMost(from.costBasis.coerceAtLeast(0))
        val left = from.quantityMicros - quantityMicros
        val remaining = if (left == 0L) null else from.copy(quantityMicros = left, costBasis = from.costBasis - cost, updatedAt = at)
        return Reduction(remaining, cost)
    }

    /**
     * Cộng [quantityMicros] (vốn [cost]) vào khoản cùng loại [existing] nếu có, không thì tạo khoản mới từ [template].
     * Giá hiện tại giữ của khoản cũ; khoản mới dùng [template].unitPrice (có thể 0, chờ tự cập nhật giá).
     */
    fun add(existing: Investment?, template: Investment, quantityMicros: Long, cost: Long, at: Long): Investment? {
        if (existing == null) return template.copy(id = 0, quantityMicros = quantityMicros, costBasis = cost, updatedAt = at)
        if (quantityMicros > Long.MAX_VALUE - existing.quantityMicros || cost > Long.MAX_VALUE - existing.costBasis) return null
        val price = existing.unitPrice.takeIf { it > 0 } ?: template.unitPrice
        return existing.copy(quantityMicros = existing.quantityMicros + quantityMicros, costBasis = existing.costBasis + cost,
            unitPrice = price, updatedAt = at)
    }

    /** Giá VND của 1 coin khi biết giá bằng USDT và giá VND của 1 USDT; thiếu giá ⇒ 0. */
    fun vndPrice(priceUsdtMicros: Long, usdtVndPrice: Long): Long =
        if (usdtVndPrice <= 0) 0 else PortfolioCalculator.marketValue(priceUsdtMicros, usdtVndPrice)
}
