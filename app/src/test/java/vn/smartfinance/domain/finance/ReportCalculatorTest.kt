package vn.smartfinance.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.Transaction
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

class ReportCalculatorTest {
    private val zone = ZoneOffset.ofHours(7)
    private val food = cat(1, "Ăn Uống", CategoryKind.EXPENSE)
    private val cafe = cat(2, "Cà phê", CategoryKind.EXPENSE, parent = 1)
    private val travel = cat(3, "Đi Lại", CategoryKind.EXPENSE)
    private val salary = cat(4, "Lương", CategoryKind.INCOME)
    private val lend = cat(5, "Cho Vay", CategoryKind.LEND)
    private val categories = listOf(food, cafe, travel, salary, lend)

    @Test fun `forecast extrapolates year to date pace and compares with same period last year`() {
        val today = LocalDate.of(2026, 3, 31) // ngày thứ 90 của năm 365 ngày
        val txs = listOf(
            tx(1, -900_000, LocalDate.of(2026, 2, 1)),
            tx(4, 5_000_000, LocalDate.of(2026, 2, 1)),
            tx(1, -600_000, LocalDate.of(2025, 3, 31)),
            tx(1, -400_000, LocalDate.of(2025, 4, 1)),
            tx(1, -777_000, LocalDate.of(2026, 4, 1)),
        )
        val f = ReportCalculator.yearForecast(txs, categories, 2026, today, zone)
        assertEquals(900_000L, f.spentToDate)
        assertEquals(900_000L * 365 / 90, f.forecast)
        assertEquals(600_000L, f.lastYearSamePeriod)
        assertEquals(1_000_000L, f.lastYearTotal)
        assertEquals(50, f.changePercent)
    }

    @Test fun `forecast without last year data has no percent`() {
        val f = ReportCalculator.yearForecast(listOf(tx(1, -1_000, LocalDate.of(2026, 1, 1))), categories, 2026, LocalDate.of(2026, 1, 1), zone)
        assertEquals(1_000L * 365, f.forecast)
        assertNull(f.changePercent)
    }

    @Test fun `heat levels round up so small days stay visible`() {
        assertEquals(0, ReportCalculator.level(0, 100))
        assertEquals(1, ReportCalculator.level(1, 100))
        assertEquals(2, ReportCalculator.level(26, 100))
        assertEquals(4, ReportCalculator.level(100, 100))
        val map = ReportCalculator.heatmap(
            listOf(tx(1, -50_000, LocalDate.of(2026, 2, 3)), tx(4, 9_000_000, LocalDate.of(2026, 2, 4))),
            categories, YearMonth.of(2026, 2), zone,
        )
        assertEquals(28, map.days.size)
        assertEquals(4, map.days[2].level)
        assertEquals("thu nhập không tô màu", 0, map.days[3].level)
    }

    @Test fun `cashflow buckets with parent and child grouping`() {
        val txs = listOf(
            tx(1, -100, LocalDate.of(2026, 1, 5)), tx(2, -300, LocalDate.of(2026, 1, 6)),
            tx(3, -250, LocalDate.of(2026, 5, 1)), tx(4, 1_000, LocalDate.of(2026, 5, 2)),
            tx(5, -999, LocalDate.of(2026, 5, 3)),
        )
        val byParent = TrendCalculator.cashflow(txs, categories, ReportGranularity.QUARTER, 2026, byParent = true, zone)
        assertEquals(listOf("Q1", "Q2", "Q3", "Q4"), byParent.buckets.map { it.label })
        assertEquals(listOf(400L, 250L, 0L, 0L), byParent.buckets.map { it.expense })
        assertEquals(1_000L, byParent.buckets[1].income)
        assertEquals(listOf(food, travel), byParent.categories)
        assertEquals(listOf(400L, 0L, 0L), byParent.buckets[0].stack)

        val byChild = TrendCalculator.cashflow(txs, categories, ReportGranularity.MONTH, 2026, byParent = false, zone)
        assertEquals(12, byChild.buckets.size)
        assertEquals(listOf(cafe, travel, food), byChild.categories)
        assertEquals(listOf(300L, 250L, 100L, 0L), byChild.categoryTotals)
    }

    @Test fun `net worth history walks back from today and ignores wallet debt moves`() {
        val wallet = Account(id = 1, profileId = 1, name = "Ví", type = AccountType.WALLET)
        val book = Account(id = 2, profileId = 1, name = "Sổ nợ", type = AccountType.DEBT_BOOK)
        val txs = listOf(
            tx(4, 10_000, LocalDate.of(2026, 10, 1)),
            tx(1, -2_000, LocalDate.of(2026, 11, 15)),
            tx(5, -5_000, LocalDate.of(2026, 11, 20)),
            tx(5, 3_000, LocalDate.of(2026, 12, 1), walletId = 2),
        )
        val points = TrendCalculator.netWorthHistory(
            current = 50_000, transactions = txs, categories = categories, accounts = listOf(wallet, book),
            granularity = ReportGranularity.MONTH, today = LocalDate.of(2026, 12, 17), zone = zone,
        )
        assertEquals(listOf("10/26", "11/26", "12/26"), points.map { it.label })
        assertEquals(listOf(49_000L, 47_000L, 50_000L), points.map { it.value })
        assertEquals(LocalDate.of(2026, 12, 17), points.last().end)

        val yearly = TrendCalculator.netWorthHistory(50_000, txs, categories, listOf(wallet, book), ReportGranularity.YEAR, LocalDate.of(2026, 12, 17), zone)
        assertEquals(listOf(50_000L), yearly.map { it.value })
    }

    private fun cat(id: Long, name: String, kind: CategoryKind, parent: Long? = null) =
        Category(id = id, profileId = 1, parentId = parent, name = name, kind = kind, color = "#0", icon = "x", sortOrder = id.toInt())

    private fun tx(categoryId: Long, amount: Long, date: LocalDate, walletId: Long = 1) = Transaction(
        profileId = 1, timestamp = date.atTime(12, 0).toInstant(zone).toEpochMilli(), amount = amount, walletId = walletId, categoryId = categoryId,
    )
}
