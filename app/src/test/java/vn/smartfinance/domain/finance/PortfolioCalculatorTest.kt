package vn.smartfinance.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import vn.smartfinance.domain.model.AssetClass
import vn.smartfinance.domain.model.Investment
import java.time.LocalDate
import java.time.ZoneOffset

class PortfolioCalculatorTest {
    private val zone = ZoneOffset.ofHours(7)
    private val today = LocalDate.of(2026, 12, 17)

    @Test fun `market value multiplies micro quantity by price without overflow`() {
        assertEquals(1_250_000_000L, PortfolioCalculator.marketValue(500_000, 2_500_000_000)) // 0,5 BTC × 2,5 tỷ
        assertEquals(Long.MAX_VALUE, PortfolioCalculator.marketValue(Long.MAX_VALUE, Long.MAX_VALUE))
        assertEquals(0L, PortfolioCalculator.marketValue(0, 1_000))
    }

    @Test fun `saving accrues simple daily interest and stops at maturity`() {
        val start = LocalDate.of(2025, 12, 17)
        val open = saving(100_000_000, 650, start, termMonths = 0)
        assertEquals(106_500_000L, PortfolioCalculator.value(open, today, zone)) // 365 ngày × 6,5%
        val sixMonths = saving(100_000_000, 650, start, termMonths = 6)
        val days = java.time.temporal.ChronoUnit.DAYS.between(start, start.plusMonths(6))
        assertEquals(100_000_000L + 100_000_000L * 650 * days / 3_650_000, PortfolioCalculator.value(sixMonths, today, zone))
        assertEquals(100_000_000L, PortfolioCalculator.value(saving(100_000_000, 650, today.plusDays(3), 0), today, zone))
    }

    @Test fun `parse and format quantity`() {
        assertEquals(500_000L, PortfolioCalculator.parseQuantity("0,5"))
        assertEquals(1_250_000L, PortfolioCalculator.parseQuantity("1.25"))
        assertEquals(100_000_000L, PortfolioCalculator.parseQuantity("100"))
        assertNull(PortfolioCalculator.parseQuantity("1,2345678"))
        assertNull(PortfolioCalculator.parseQuantity("abc"))
        assertEquals("0,5", PortfolioCalculator.formatQuantity(500_000))
        assertEquals("100", PortfolioCalculator.formatQuantity(100_000_000))
        assertEquals("1400", PortfolioCalculator.formatQuantity(1_400_000_000))
        assertEquals("1.400", PortfolioCalculator.formatQuantity(1_400_000_000, grouped = true))
        assertEquals("1.234.567,5", PortfolioCalculator.formatQuantity(1_234_567_500_000, grouped = true))
    }

    @Test fun `comprehensive net worth adds investments and merges savings in allocation`() {
        val base = NetWorth(wallets = 10_000_000, savings = 20_000_000, receivables = 5_000_000, payables = 3_000_000)
        val stock = Investment(profileId = 1, assetClass = AssetClass.STOCK, name = "FPT", quantityMicros = 100_000_000,
            unitPrice = 100_000, costBasis = 8_000_000, startAt = 0, updatedAt = 0)
        val deposit = saving(30_000_000, 0, today, 0)
        val summary = PortfolioCalculator.summarize(base, listOf(stock, deposit), today, zone)

        assertEquals(40_000_000L, summary.invested)
        assertEquals(32_000_000L + 40_000_000L, summary.total)
        assertEquals(2_000_000L, summary.holdings.first { it.investment.name == "FPT" }.profit)
        val slices = summary.slices.associate { it.group to it.value }
        assertEquals(50_000_000L, slices[AllocationGroup.SAVINGS])
        assertEquals(10_000_000L, slices[AllocationGroup.STOCK])
        assertEquals(AllocationGroup.SAVINGS, summary.slices.first().group)
        assertNull("không có lát vàng khi giá trị 0", slices[AllocationGroup.GOLD])
    }

    private fun saving(principal: Long, bps: Int, start: LocalDate, termMonths: Int) = Investment(
        profileId = 1, assetClass = AssetClass.SAVING, name = "Sổ", costBasis = principal, interestRateBps = bps,
        startAt = start.atStartOfDay(zone).toInstant().toEpochMilli(), termMonths = termMonths, updatedAt = 0,
    )
}
