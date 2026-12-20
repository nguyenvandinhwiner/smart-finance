package vn.smartfinance.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.smartfinance.domain.model.Budget
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.Transaction
import java.time.YearMonth
import java.time.ZoneOffset

class AdviceStatsTest {
    private val zone = ZoneOffset.UTC
    private val current = YearMonth.of(2026, 12)
    private val essentials = Category(1, P, null, "Thiết Yếu", CategoryKind.EXPENSE, "#000", "home")
    private val food = Category(2, P, 1, "Ăn Uống", CategoryKind.EXPENSE, "#000", "restaurant")
    private val salary = Category(3, P, null, "Lương", CategoryKind.INCOME, "#000", "work")
    private val lend = Category(4, P, null, "Cho Vay", CategoryKind.LEND, "#000", "x")
    private val cats = listOf(essentials, food, salary, lend)

    @Test fun `trung binh 3 thang tron ven, bo thang hien tai va khoan khong dua vao bao cao`() {
        val txs = listOf(
            tx(2, -300_000, YearMonth.of(2026, 9), "Cà phê"),
            tx(2, -300_000, YearMonth.of(2026, 10), "ca phe"),
            tx(2, -300_000, YearMonth.of(2026, 11), "Phở"),
            tx(2, -900_000, current, "cà phê"), // tháng đang chạy: bỏ
            tx(2, -500_000, YearMonth.of(2026, 11), "quà", exclude = true),
            tx(1, -150_000, YearMonth.of(2026, 11), "điện"),
            tx(3, 15_000_000, YearMonth.of(2026, 11), "lương"),
            tx(4, -1_000_000, YearMonth.of(2026, 11), "cho vay"), // nợ: bỏ
        )
        val input = AdviceStats.build(txs, cats, listOf(Budget(1, P, 2, 250_000, startAt = 0)), current, zone)
        assertEquals(3, input.months)
        val foodStat = input.categories.single { it.name == "Ăn Uống" }
        assertEquals(300_000, foodStat.monthlyAverage)
        assertEquals("Thiết Yếu", foodStat.parent)
        assertEquals(250_000L, foodStat.budget)
        assertEquals("Cà phê", foodStat.notes.first().text)
        assertEquals(2, foodStat.notes.first().count)
        val group = input.categories.single { it.name == "Thiết Yếu" }
        assertEquals(50_000, group.monthlyAverage)
        assertEquals(350_000, group.groupAverage)
        assertEquals(5_000_000, input.monthlyIncome)
        assertEquals(350_000, input.monthlyExpense)
        assertFalse(input.categories.any { it.name == "Cho Vay" })
    }

    @Test fun `nguoi moi chua co thang tron ven thi dung thang hien tai`() {
        val txs = List(12) { tx(2, -50_000, current, "bánh mì") }
        val input = AdviceStats.build(txs, cats, emptyList(), current, zone)
        assertEquals(1, input.months)
        assertEquals(600_000, input.categories.single { it.name == "Ăn Uống" }.monthlyAverage)
        assertTrue(input.hasEnoughData)
    }

    private var id = 1L
    private fun tx(category: Long, amount: Long, month: YearMonth, note: String, exclude: Boolean = false) = Transaction(
        id = id++, profileId = P, timestamp = month.atDay(10).atStartOfDay(zone).toInstant().toEpochMilli(),
        amount = amount, walletId = 1, categoryId = category, note = note, excludeFromReport = exclude,
    )

    private companion object {
        const val P = 1L
    }
}
