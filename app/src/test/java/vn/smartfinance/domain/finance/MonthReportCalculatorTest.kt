package vn.smartfinance.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.Transaction
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

class MonthReportCalculatorTest {
    private val zone = ZoneOffset.ofHours(7)
    private val food = cat(1, "Ăn Uống", CategoryKind.EXPENSE)
    private val cafe = cat(2, "Cà phê", CategoryKind.EXPENSE, parent = 1)
    private val travel = cat(3, "Đi Lại", CategoryKind.EXPENSE)
    private val salary = cat(4, "Lương", CategoryKind.INCOME)
    private val lend = cat(5, "Cho Vay", CategoryKind.LEND)
    private val categories = listOf(food, cafe, travel, salary, lend)
    private val december = YearMonth.of(2026, 12)

    // 14/12/2026 là Thứ Hai, 15/12 Thứ Ba, 20/12 Chủ Nhật.
    private val txs = listOf(
        tx(4, 20_000_000, LocalDate.of(2026, 12, 1)),
        tx(1, -300_000, LocalDate.of(2026, 12, 14), event = "Sinh nhật"),
        tx(2, -100_000, LocalDate.of(2026, 12, 14), walletId = 2),
        tx(3, -600_000, LocalDate.of(2026, 12, 15)),
        tx(1, -1_000_000, LocalDate.of(2026, 12, 20), event = " Sinh nhật "),
        tx(5, -5_000_000, LocalDate.of(2026, 12, 20)),
        tx(1, -999, LocalDate.of(2026, 12, 21)).copy(excludeFromReport = true),
        tx(1, -1_000_000, LocalDate.of(2026, 11, 10)),
    )
    private val report = MonthReportCalculator.build(txs, categories, december, LocalDate.of(2026, 12, 20), zone)

    @Test fun `summary counts only income and expense categories in the month`() {
        assertEquals(20_000_000L, report.income)
        assertEquals(2_000_000L, report.expense)
        assertEquals(18_000_000L, report.net)
        assertEquals(90.0, report.savingsRate!!, 0.001)
        assertEquals(1_000_000L, report.previousExpense)
        assertEquals(100, report.expenseChangePercent)
        assertEquals(20, report.daysElapsed)
        assertEquals(100_000L, report.averageDailyExpense)
    }

    @Test fun `thang dang do so voi cung ky thang truoc, thang tron so voi ca thang`() {
        val withLateNovember = txs + tx(1, -3_000_000, LocalDate.of(2026, 11, 25))
        val running = MonthReportCalculator.build(withLateNovember, categories, december, LocalDate.of(2026, 12, 20), zone)
        assertEquals(1_000_000L, running.previousSamePeriodExpense)
        assertEquals(4_000_000L, running.previousExpense)
        assertEquals(100, running.expenseChangePercent)
        assertEquals(1_000_000L, running.expenseByCategory.first { it.category.id == 1L }.previous)
        val finished = MonthReportCalculator.build(withLateNovember, categories, december, LocalDate.of(2027, 1, 5), zone)
        assertNull(finished.previousSamePeriodExpense)
        assertEquals(-50, finished.expenseChangePercent)
        assertEquals(4_000_000L, finished.expenseByCategory.first { it.category.id == 1L }.previous)
    }

    @Test fun `subcategories roll up into parent with share and previous month`() {
        val first = report.expenseByCategory.first()
        assertEquals(food, first.category)
        assertEquals(1_400_000L, first.amount)
        assertEquals(70.0, first.percent, 0.001)
        assertEquals(1_000_000L, first.previous)
        assertEquals(listOf(food, travel), report.expenseByCategory.map { it.category })
        assertEquals(listOf(salary), report.incomeByCategory.map { it.category })
    }

    @Test fun `weekday wallet event and largest breakdowns`() {
        assertEquals(400_000L, report.weekdayExpense[0])
        assertEquals(600_000L, report.weekdayExpense[1])
        assertEquals(1_000_000L, report.weekdayExpense[6])
        assertEquals(LabelTotal("1", 1_900_000, 3), report.walletExpense.first())
        assertEquals(listOf(LabelTotal("Sinh nhật", 1_300_000, 2)), report.eventExpense)
        assertEquals(-1_000_000L, report.largestExpenses.first().amount)
        assertTrue(report.largestExpenses.none { it.categoryId == lend.id })
    }

    @Test fun `days elapsed for past current and future months`() {
        val today = LocalDate.of(2026, 12, 20)
        assertEquals(30, MonthReportCalculator.daysElapsed(YearMonth.of(2026, 11), today))
        assertEquals(20, MonthReportCalculator.daysElapsed(december, today))
        assertEquals(0, MonthReportCalculator.daysElapsed(YearMonth.of(2027, 1), today))
    }

    @Test fun `empty month has no rates`() {
        val empty = MonthReportCalculator.build(emptyList(), categories, december, LocalDate.of(2026, 12, 20), zone)
        assertNull(empty.savingsRate)
        assertNull(empty.expenseChangePercent)
        assertTrue(empty.expenseByCategory.isEmpty())
        assertEquals(0L, empty.averageDailyExpense)
    }

    private fun cat(id: Long, name: String, kind: CategoryKind, parent: Long? = null) =
        Category(id = id, profileId = 1, parentId = parent, name = name, kind = kind, color = "#0", icon = "x", sortOrder = id.toInt())

    private fun tx(categoryId: Long, amount: Long, date: LocalDate, walletId: Long = 1, event: String? = null) = Transaction(
        profileId = 1, timestamp = date.atTime(12, 0).toInstant(zone).toEpochMilli(), amount = amount,
        walletId = walletId, categoryId = categoryId, event = event,
    )
}
