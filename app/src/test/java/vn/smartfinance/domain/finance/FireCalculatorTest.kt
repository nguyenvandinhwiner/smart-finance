package vn.smartfinance.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.Transaction
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

class FireCalculatorTest {
    private val zone = ZoneOffset.ofHours(7)
    private val categories = listOf(
        Category(id = 1, profileId = 1, name = "Ăn Uống", kind = CategoryKind.EXPENSE, color = "#0", icon = "x"),
        Category(id = 2, profileId = 1, name = "Lương", kind = CategoryKind.INCOME, color = "#0", icon = "x"),
    )

    @Test fun `baseline averages complete months and ignores the current month`() {
        val txs = listOf(
            tx(1, -6_000_000, LocalDate.of(2026, 10, 5)), tx(2, 20_000_000, LocalDate.of(2026, 10, 1)),
            tx(1, -4_000_000, LocalDate.of(2026, 11, 5)), tx(2, 20_000_000, LocalDate.of(2026, 11, 1)),
            tx(1, -99_000_000, LocalDate.of(2026, 12, 2)),
        )
        val b = FireCalculator.baseline(txs, categories, YearMonth.of(2026, 12), zone)
        assertEquals(2, b.months)
        assertEquals(5_000_000L, b.avgMonthlyExpense)
        assertEquals(20_000_000L, b.avgMonthlyIncome)
        assertEquals(75.0, b.savingRatePercent ?: 0.0, 0.001)
        assertEquals(15_000_000L, b.monthlySaving)
    }

    @Test fun `new user falls back to the current month and empty data is zero`() {
        val b = FireCalculator.baseline(listOf(tx(1, -1_000_000, LocalDate.of(2026, 12, 2))), categories, YearMonth.of(2026, 12), zone)
        assertEquals(1, b.months)
        assertEquals(1_000_000L, b.avgMonthlyExpense)
        assertNull(b.savingRatePercent)
        assertEquals(0, FireCalculator.baseline(emptyList(), categories, YearMonth.of(2026, 12), zone).months)
    }

    @Test fun `FI number for 3,5 4 and 5 percent withdrawal`() {
        val plan = FireCalculator.plan(annualExpense = 120_000_000, startCapital = 0, monthlyContribution = 0, annualReturnBps = 0)
        assertEquals(listOf(3_428_571_428L, 3_000_000_000L, 2_400_000_000L), plan.targets.map { it.fiNumber })
        assertNull("không góp, không lãi ⇒ không bao giờ đạt", plan.targets.first().monthsToReach)
    }

    @Test fun `months to reach with zero return is a simple division`() {
        val plan = FireCalculator.plan(annualExpense = 120_000_000, startCapital = 400_000_000, monthlyContribution = 20_000_000, annualReturnBps = 0)
        val fourPercent = plan.targets.first { it.withdrawalRateBps == 400 }
        assertEquals(130, fourPercent.monthsToReach) // (3 tỷ − 400tr) / 20tr
        assertEquals(400_000_000L, plan.yearlyCapital.first())
        assertEquals(640_000_000L, plan.yearlyCapital[1])
    }

    @Test fun `compound return reaches sooner and existing capital counts as reached`() {
        val slow = FireCalculator.plan(120_000_000, 400_000_000, 20_000_000, 0).targets[1].monthsToReach ?: 0
        val fast = FireCalculator.plan(120_000_000, 400_000_000, 20_000_000, 800).targets[1].monthsToReach ?: 0
        assert(fast < slow)
        assertEquals(0, FireCalculator.plan(120_000_000, 5_000_000_000, 0, 0).targets.first().monthsToReach)
    }

    private fun tx(categoryId: Long, amount: Long, date: LocalDate) = Transaction(
        profileId = 1, timestamp = date.atTime(12, 0).toInstant(zone).toEpochMilli(), amount = amount, walletId = 1, categoryId = categoryId,
    )

    @Test
    fun `kich ban than trong va toi uu quanh gia dinh ky vong`() {
        assertEquals(700, FireScenario.CONSERVATIVE.returnBps(950))
        assertEquals(1_200, FireScenario.OPTIMISTIC.returnBps(950))
        assertEquals(25_000_000L, FireScenario.CONSERVATIVE.contribution(30_000_000))
        assertEquals(35_000_000L, FireScenario.OPTIMISTIC.contribution(30_000_000))
        assertEquals(0, FireScenario.CONSERVATIVE.returnBps(100))
    }

    @Test
    fun `tien do va thu nhap thu dong theo quy tac 4 phan tram`() {
        assertEquals(6.42, FireCalculator.progressPercent(425_000_000, 6_620_000_000), 0.01)
        assertEquals(100.0, FireCalculator.progressPercent(9, 5), 0.0)
        assertEquals(0.0, FireCalculator.progressPercent(-5, 5), 0.0)
        assertEquals(22_066_666L, FireCalculator.monthlyPassiveIncome(6_620_000_000))
    }
}
