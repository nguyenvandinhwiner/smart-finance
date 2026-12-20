package vn.smartfinance.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Test
import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.domain.model.AssetClass
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.Investment
import vn.smartfinance.domain.model.Transaction
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

class InvestmentHistoryTest {
    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 3, 10)
    private val cats = listOf(
        Category(id = 1, profileId = 1, name = "Lương", kind = CategoryKind.INCOME, color = "#0", icon = "x"),
        Category(id = 2, profileId = 1, name = InvestmentHistory.BUY_CATEGORY, kind = CategoryKind.ADJUSTMENT, color = "#0", icon = "x"),
        Category(id = 3, profileId = 1, name = InvestmentHistory.SELL_CATEGORY, kind = CategoryKind.ADJUSTMENT, color = "#0", icon = "x"),
    )
    private val accounts = listOf(Account(id = 1, profileId = 1, name = "Ví", type = AccountType.WALLET))

    // Lương 10tr tháng 1; mua cổ phiếu A 4tr từ ví ngày 5/2 (giờ trị giá 5tr); bán hết cổ phiếu B ngày 2/3 thu 2tr về ví
    // (B có sẵn từ trước, không còn trong danh mục). Hiện tại: ví 8tr, đầu tư 5tr.
    private val txs = listOf(
        tx(LocalDate.of(2026, 1, 5), 10_000_000, 1),
        tx(LocalDate.of(2026, 2, 5), -4_000_000, 2),
        tx(LocalDate.of(2026, 3, 2), 2_000_000, 3),
    )
    private val holdings = listOf(Holding(stock(LocalDate.of(2026, 2, 5), cost = 4_000_000), value = 5_000_000))
    private val now = NetWorth(wallets = 8_000_000, savings = 0, receivables = 0, payables = 0)

    @Test fun `gia tri dau tu theo moc`() {
        val sales = InvestmentHistory.sales(txs, cats, zone)
        assertEquals(5_000_000L, InvestmentHistory.valueAt(today, today, holdings, sales, zone))
        assertEquals(6_000_000L, InvestmentHistory.valueAt(LocalDate.of(2026, 2, 28), today, holdings, sales, zone))
        assertEquals(2_000_000L, InvestmentHistory.valueAt(LocalDate.of(2026, 1, 31), today, holdings, sales, zone))
    }

    @Test fun `lich su tai san rong gom dau tu, mua ban chi chuyen lop`() {
        val history = NetWorthBreakdown.history(now, txs, cats, accounts, null, today, zone, holdings)
        val (jan, feb, mar) = history
        assertEquals(listOf(10_000_000L, 2_000_000L, 12_000_000L), listOf(jan.wallets, jan.investments, jan.total))
        assertEquals(listOf(6_000_000L, 6_000_000L, 12_000_000L), listOf(feb.wallets, feb.investments, feb.total))
        assertEquals(PortfolioSummary(now, holdings).total, mar.total)

        val points = TrendCalculator.netWorthHistory(now.total, txs, cats, accounts, ReportGranularity.MONTH, today, zone, holdings)
        assertEquals(history.map { it.total }, points.map { it.value })
    }

    @Test fun `thay doi trong thang tinh ca dau tu`() {
        val marchTx = txs.filter { it.timestamp >= LocalDate.of(2026, 3, 1).atStartOfDay(zone).toInstant().toEpochMilli() }
        val investDelta = HomeDashboard.monthInvestmentDelta(PortfolioSummary(now, holdings), marchTx, cats, today, zone)
        assertEquals(5_000_000L - 6_000_000L, investDelta)
        val change = HomeDashboard.monthChange(13_000_000, marchTx, cats, accounts, investDelta)
        assertEquals(1_000_000L, change.delta)
    }

    @Test fun `thang da qua co so chot thi dung so chot cuoi thang`() {
        val locked = mapOf(YearMonth.of(2026, 2) to 7_500_000L)
        val sales = InvestmentHistory.sales(txs, cats, zone)
        assertEquals(7_500_000L, InvestmentHistory.valueAt(LocalDate.of(2026, 2, 28), today, holdings, sales, zone, locked))
        // Giữa tháng không phải mốc chốt ⇒ vẫn ước theo vốn; tháng 1 chưa có số chốt ⇒ theo vốn.
        assertEquals(6_000_000L, InvestmentHistory.valueAt(LocalDate.of(2026, 2, 15), today, holdings, sales, zone, locked))
        assertEquals(2_000_000L, InvestmentHistory.valueAt(LocalDate.of(2026, 1, 31), today, holdings, sales, zone, locked))

        val feb = NetWorthBreakdown.history(now, txs, cats, accounts, null, today, zone, holdings, locked)[1]
        assertEquals(listOf(6_000_000L, 7_500_000L, 13_500_000L), listOf(feb.wallets, feb.investments, feb.total))
        val summary = PortfolioSummary(now, holdings, locked)
        val marchTx = txs.filter { it.timestamp >= LocalDate.of(2026, 3, 1).atStartOfDay(zone).toInstant().toEpochMilli() }
        assertEquals(5_000_000L - 7_500_000L, HomeDashboard.monthInvestmentDelta(summary, marchTx, cats, today, zone))
    }

    private fun stock(start: LocalDate, cost: Long) = Investment(
        profileId = 1, assetClass = AssetClass.STOCK, name = "A", costBasis = cost,
        startAt = start.atStartOfDay(zone).toInstant().toEpochMilli(), updatedAt = 0,
    )

    private fun tx(day: LocalDate, amount: Long, category: Long) =
        Transaction(profileId = 1, timestamp = day.atStartOfDay(zone).toInstant().toEpochMilli(), amount = amount, walletId = 1, categoryId = category)
}
