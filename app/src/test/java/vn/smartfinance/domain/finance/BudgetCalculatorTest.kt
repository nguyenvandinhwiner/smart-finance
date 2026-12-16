package vn.smartfinance.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import vn.smartfinance.domain.model.Budget
import vn.smartfinance.domain.model.BudgetPeriod
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.Transaction
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

class BudgetCalculatorTest {
    private val zone = ZoneOffset.ofHours(7)
    private val month = YearMonth.of(2026, 12)
    private val today = LocalDate.of(2026, 12, 10)

    private val food = cat(1, "Ăn Uống")
    private val cafe = cat(2, "Cà phê", parent = 1)
    private val street = cat(3, "Ăn vặt", parent = 1)
    private val travel = cat(4, "Đi Lại")
    private val salary = Category(id = 5, profileId = 1, name = "Lương", kind = CategoryKind.INCOME, color = "#0", icon = "x")
    private val categories = listOf(food, cafe, street, travel, salary)

    @Test fun `pace compares spend ratio with elapsed days using exact integers`() {
        // 10/31 tháng đã qua: chi 3.000 trên 10.000 (30%) > 32,2%? Không ⇒ xanh; 3.300 (33%) ⇒ vàng.
        assertEquals(BudgetPace.ON_TRACK, BudgetCalculator.pace(3_000, 10_000, 10, 31))
        assertEquals(BudgetPace.AHEAD, BudgetCalculator.pace(3_300, 10_000, 10, 31))
        assertEquals(BudgetPace.OVER, BudgetCalculator.pace(10_001, 10_000, 31, 31))
        assertEquals("đúng hạn mức chưa phải vượt", BudgetPace.ON_TRACK, BudgetCalculator.pace(10_000, 10_000, 31, 31))
    }

    @Test fun `elapsed days for past current and future months`() {
        assertEquals(30, BudgetCalculator.elapsedDays(YearMonth.of(2026, 11), today))
        assertEquals(10, BudgetCalculator.elapsedDays(month, today))
        assertEquals(0, BudgetCalculator.elapsedDays(YearMonth.of(2027, 1), today))
    }

    @Test fun `parent spend includes children and only this month counts`() {
        val budgets = listOf(budget(1, 1_000_000), budget(2, 100_000), budget(null, 5_000_000))
        val txs = listOf(
            tx(1, -200_000, 5), tx(2, -150_000, 6), tx(3, -50_000, 7),
            tx(4, -80_000, 8), tx(5, 9_000_000, 1),
            tx(2, -999_000, 1, YearMonth.of(2026, 11)),
            tx(1, -40_000, 9, excluded = true),
        )
        val overview = BudgetCalculator.build(budgets, categories, txs, month, today, zone)

        assertEquals(480_000L, overview.total?.spent)
        val (parent, child) = overview.lines
        assertEquals(food, parent.category)
        assertEquals(400_000L, parent.spent)
        assertEquals(BudgetPace.AHEAD, parent.pace) // 40% > 10/31
        assertEquals(cafe, child.category)
        assertEquals(150_000L, child.spent)
        assertEquals(BudgetPace.OVER, child.pace)
        assertEquals(-50_000L, child.remaining)
        assertEquals("Ăn vặt chưa có ngân sách nên không hiện", 2, overview.lines.size)
        assertEquals(listOf(travel), overview.unbudgeted.map { it.category })
        assertEquals(10.0 / 31, overview.timeFraction, 1e-9)
    }

    @Test fun `child budget alone shows parent as header without limit`() {
        val overview = BudgetCalculator.build(listOf(budget(3, 50_000)), categories, listOf(tx(3, -20_000, 2)), month, today, zone)
        assertNull(overview.total)
        assertNull(overview.lines.first().limit)
        assertEquals(street, overview.lines[1].category)
        assertEquals(BudgetPace.AHEAD, overview.lines[1].pace)
    }

    @Test fun `latest budget started before month end wins`() {
        val old = budget(4, 100_000).copy(id = 1, startAt = 0)
        val newer = budget(4, 300_000).copy(id = 2, startAt = LocalDate.of(2026, 12, 5).atStartOfDay(zone).toInstant().toEpochMilli())
        val future = budget(4, 900_000).copy(id = 3, startAt = LocalDate.of(2027, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli())
        val weekly = budget(4, 1).copy(id = 4, period = BudgetPeriod.WEEKLY)
        val line = BudgetCalculator.build(listOf(old, newer, future, weekly), categories, emptyList(), month, today, zone).lines.single()
        assertEquals(300_000L, line.limit)
    }

    private fun cat(id: Long, name: String, parent: Long? = null) =
        Category(id = id, profileId = 1, parentId = parent, name = name, kind = CategoryKind.EXPENSE, color = "#0", icon = "x", sortOrder = id.toInt())

    private fun budget(categoryId: Long?, limit: Long) =
        Budget(id = categoryId ?: 99, profileId = 1, categoryId = categoryId, limitAmount = limit, startAt = 0)

    private fun tx(categoryId: Long, amount: Long, day: Int, m: YearMonth = month, excluded: Boolean = false) = Transaction(
        profileId = 1, timestamp = m.atDay(day).atTime(12, 0).toInstant(zone).toEpochMilli(), amount = amount,
        walletId = 1, categoryId = categoryId, excludeFromReport = excluded,
    )
}
