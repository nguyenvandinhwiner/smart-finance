package vn.smartfinance.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.smartfinance.domain.model.AssetClass
import vn.smartfinance.domain.model.Investment

class InvestmentTradingTest {
    private fun inv(name: String, qty: Long, cost: Long, price: Long = 0, cls: AssetClass = AssetClass.CRYPTO, symbol: String? = null) =
        Investment(id = 1, profileId = 1, assetClass = cls, name = name, symbol = symbol, quantityMicros = qty, unitPrice = price,
            costBasis = cost, startAt = 0, updatedAt = 0)

    @Test fun `nhan biet USDT theo ten hoac ma`() {
        assertTrue(InvestmentTrading.isUsdt(inv("USDT", 1, 0)))
        assertTrue(InvestmentTrading.isUsdt(inv("Tether ví Binance", 1, 0, symbol = "usdt")))
        assertFalse(InvestmentTrading.isUsdt(inv("BTC", 1, 0)))
        assertFalse(InvestmentTrading.isUsdt(inv("USDT", 1, 0, cls = AssetClass.STOCK)))
    }

    @Test fun `ban mot phan bot von theo ty le, ban het xoa khoan`() {
        val fpt = inv("FPT", 100_000_000, 9_000_000, cls = AssetClass.STOCK) // 100 cp, vốn 9tr
        val cut = InvestmentTrading.reduce(fpt, 25_000_000, at = 5)
        assertEquals(2_250_000L, cut.costRemoved)
        assertEquals(75_000_000L to 6_750_000L, cut.remaining!!.quantityMicros to cut.remaining!!.costBasis)
        val all = InvestmentTrading.reduce(fpt, 100_000_000, at = 5)
        assertNull(all.remaining)
        assertEquals(9_000_000L, all.costRemoved)
    }

    @Test fun `khoan chua co von thi von lay theo gia hien tai`() {
        assertEquals(2_600_000L, InvestmentTrading.costOf(inv("USDT", 500_000_000, 0, price = 26_000), 100_000_000))
    }

    @Test fun `nhan so luong voi gia USDT dang micro`() {
        // 0,01 BTC × 97.123,45 USDT = 971,2345 USDT
        assertEquals(971_234_500L, InvestmentTrading.multiplyMicros(10_000, 97_123_450_000))
        assertNull(InvestmentTrading.multiplyMicros(Long.MAX_VALUE, Long.MAX_VALUE))
    }

    @Test fun `cong vao khoan co san giu gia cu, khoan moi lay mau`() {
        val usdt = inv("USDT", 100_000_000, 2_600_000, price = 26_000)
        val merged = InvestmentTrading.add(usdt, inv("USDT", 0, 0, price = 1), 50_000_000, 1_000_000, at = 9)!!
        assertEquals(Triple(150_000_000L, 3_600_000L, 26_000L), Triple(merged.quantityMicros, merged.costBasis, merged.unitPrice))
        val fresh = InvestmentTrading.add(null, inv("ETH", 0, 0, price = 90_000_000), 2_000_000, 180_000_000, at = 9)!!
        assertEquals(0L, fresh.id)
        assertEquals(2_000_000L to 180_000_000L, fresh.quantityMicros to fresh.costBasis)
    }

    @Test fun `quy doi gia coin ra dong qua gia USDT`() {
        assertEquals(2_525_209_700L, InvestmentTrading.vndPrice(97_123_450_000, 26_000))
        assertEquals(0L, InvestmentTrading.vndPrice(97_123_450_000, 0))
    }
}
