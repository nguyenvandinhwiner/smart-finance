package vn.smartfinance.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Test
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.Transaction
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

class IncomeExpenseStatsTest {
    private val zone = ZoneOffset.UTC
    private val cats = listOf(
        Category(id = 1, profileId = 1, name = "Lương", kind = CategoryKind.INCOME, color = "#0", icon = "x"),
        Category(id = 2, profileId = 1, name = "Thưởng", kind = CategoryKind.INCOME, color = "#0", icon = "x", parentId = 1),
        Category(id = 3, profileId = 1, name = "Ăn uống", kind = CategoryKind.EXPENSE, color = "#0", icon = "x"),
        Category(id = 4, profileId = 1, name = "Bố Mẹ", kind = CategoryKind.EXPENSE, color = "#0", icon = "x"),
        Category(id = 5, profileId = 1, name = "Lãi", kind = CategoryKind.INCOME, color = "#0", icon = "x"),
    )
    private val today = LocalDate.of(2026, 12, 17)

    private fun tx(day: LocalDate, amount: Long, category: Long, exclude: Boolean = false) =
        Transaction(profileId = 1, timestamp = day.atStartOfDay(zone).toInstant().toEpochMilli(), amount = amount, walletId = 1,
            categoryId = category, excludeFromReport = exclude)

    private val txs = listOf(
        tx(LocalDate.of(2025, 6, 1), 20_000_000, 1),
        tx(LocalDate.of(2025, 6, 2), -5_000_000, 3),
        tx(LocalDate.of(2026, 10, 1), 30_000_000, 1),
        tx(LocalDate.of(2026, 10, 2), 10_000_000, 2),
        tx(LocalDate.of(2026, 11, 3), -8_000_000, 4),
        tx(LocalDate.of(2026, 12, 1), 25_000_000, 1),
        tx(LocalDate.of(2026, 12, 2), 1_000_000, 5),
        tx(LocalDate.of(2026, 12, 3), -2_000_000, 3),
        tx(LocalDate.of(2026, 12, 4), -9_000_000, 3, exclude = true),
    )

    @Test fun `bang moc thoi gian`() {
        val rows = IncomeExpenseStats.summary(txs, cats, today, zone)
        assertEquals(listOf("Tháng 12/2026", "Quý 4/2026", "Năm 2026 (đến nay)", "Năm 2025"), rows.map { it.label })
        assertEquals(26_000_000L to 2_000_000L, rows[0].income to rows[0].expense)
        assertEquals(66_000_000L to 10_000_000L, rows[1].income to rows[1].expense)
        assertEquals(75.0, rows[3].savingRate!!, 0.001)
    }

    @Test fun `ky luc va nguon thu theo danh muc`() {
        val year = IncomeExpenseStats.range(StatsPeriod.THIS_YEAR, today, null)
        val best = IncomeExpenseStats.highestIncomeMonth(txs, cats, year, zone)!!
        assertEquals(YearMonth.of(2026, 10) to 40_000_000L, best.month to best.amount)
        assertEquals(listOf("Lương", "Thưởng"), best.topGroups)
        assertEquals(YearMonth.of(2026, 11), IncomeExpenseStats.highestExpenseMonth(txs, cats, year, zone)!!.month)
        val sources = IncomeExpenseStats.incomeSources(txs, cats, year, zone)
        assertEquals(listOf("Lương" to 55_000_000L, "Thưởng" to 10_000_000L, "Lãi" to 1_000_000L), sources.map { it.name to it.amount })
    }

    @Test fun `khoang thoi gian theo tab`() {
        assertEquals(LocalDate.of(2026, 10, 1), IncomeExpenseStats.range(StatsPeriod.THIS_QUARTER, today, null).from)
        assertEquals(LocalDate.of(2025, 6, 1), IncomeExpenseStats.range(StatsPeriod.ALL, today, LocalDate.of(2025, 6, 1)).from)
        assertEquals(LocalDate.of(2026, 12, 18), IncomeExpenseStats.range(StatsPeriod.THIS_MONTH, today, null).toExclusive)
    }
}
