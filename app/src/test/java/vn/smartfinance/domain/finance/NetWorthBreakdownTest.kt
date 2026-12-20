package vn.smartfinance.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Test
import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.Transaction
import java.time.LocalDate
import java.time.ZoneOffset

class NetWorthBreakdownTest {
    private val zone = ZoneOffset.UTC
    private val cats = listOf(
        Category(id = 1, profileId = 1, name = "Lương", kind = CategoryKind.INCOME, color = "#0", icon = "x"),
        Category(id = 2, profileId = 1, name = "Cho Vay", kind = CategoryKind.LEND, color = "#0", icon = "x"),
        Category(id = 3, profileId = 1, name = "Chuyển", kind = CategoryKind.ADJUSTMENT, color = "#0", icon = "x"),
    )
    private val accounts = listOf(
        Account(id = 1, profileId = 1, name = "Ví", type = AccountType.WALLET),
        Account(id = 2, profileId = 1, name = "TK", type = AccountType.SAVING),
        Account(id = 3, profileId = 1, name = "Sổ nợ", type = AccountType.DEBT_BOOK),
    )

    private fun tx(day: LocalDate, amount: Long, wallet: Long, category: Long) =
        Transaction(profileId = 1, timestamp = day.atStartOfDay(zone).toInstant().toEpochMilli(), amount = amount, walletId = wallet, categoryId = category)

    @Test fun `tinh lui tung lop va tong khop`() {
        val txs = listOf(
            tx(LocalDate.of(2026, 1, 5), 10_000_000, 1, 1), // lương vào ví
            tx(LocalDate.of(2026, 2, 3), -3_000_000, 1, 3), // chuyển ví → tiết kiệm
            tx(LocalDate.of(2026, 2, 3), 3_000_000, 2, 3),
            tx(LocalDate.of(2026, 3, 1), -1_000_000, 1, 2), // cho vay từ ví
        )
        val now = NetWorth(wallets = 6_000_000, savings = 3_000_000, receivables = 1_000_000, payables = 0)
        val history = NetWorthBreakdown.history(now, txs, cats, accounts, null, LocalDate.of(2026, 3, 10), zone)
        assertEquals(3, history.size)
        val (jan, feb, mar) = history
        assertEquals(listOf(10_000_000L, 0L, 0L), listOf(jan.wallets, jan.savings, jan.debt))
        assertEquals(listOf(7_000_000L, 3_000_000L, 0L), listOf(feb.wallets, feb.savings, feb.debt))
        assertEquals(listOf(6_000_000L, 3_000_000L, 1_000_000L), listOf(mar.wallets, mar.savings, mar.debt))
        assertEquals(10_000_000L, mar.total)
        assertEquals(LocalDate.of(2026, 1, 31), jan.end)
        // Giới hạn số tháng: chỉ giữ tháng hiện tại + 1 tháng trước.
        assertEquals(2, NetWorthBreakdown.history(now, txs, cats, accounts, 1, LocalDate.of(2026, 3, 10), zone).size)
    }

    @Test fun `chi so suc khoe tai chinh`() {
        val summary = PortfolioSummary(NetWorth(wallets = 60, savings = 40, receivables = 0, payables = 5), emptyList())
        val health = NetWorthBreakdown.health(summary, avgMonthlyExpense = 10)
        assertEquals(5.0, health.debtRatioPercent!!, 0.001)
        assertEquals(10.0, health.emergencyMonths!!, 0.001)
        assertEquals("Rất an toàn", health.debtStatus)
        assertEquals("Vượt mục tiêu (6 tháng)", health.emergencyStatus)
        assertEquals("Cần bổ sung", FinancialHealth(null, 2.0).emergencyStatus)
    }
}
