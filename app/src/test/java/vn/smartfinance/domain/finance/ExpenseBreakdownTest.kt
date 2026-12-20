package vn.smartfinance.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.Transaction
import java.time.LocalDate
import java.time.ZoneOffset

class ExpenseBreakdownTest {
    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 12, 17)
    private val cats = listOf(cat(1, "Ăn uống"), cat(2, "Cà phê", parent = 1), cat(3, "Bố Mẹ"), cat(4, "Lương", CategoryKind.INCOME)) +
        (10L..16L).map { cat(it, "Nhóm $it") }

    private fun cat(id: Long, name: String, kind: CategoryKind = CategoryKind.EXPENSE, parent: Long? = null) =
        Category(id = id, profileId = 1, parentId = parent, name = name, kind = kind, color = "#0", icon = "x")

    private fun tx(day: LocalDate, amount: Long, category: Long, exclude: Boolean = false) = Transaction(
        profileId = 1, timestamp = day.atStartOfDay(zone).toInstant().toEpochMilli(), amount = amount, walletId = 1,
        categoryId = category, excludeFromReport = exclude,
    )

    private val txs = listOf(
        tx(LocalDate.of(2026, 12, 2), -1_000_000, 1),
        tx(LocalDate.of(2026, 12, 3), -500_000, 2), // con ⇒ gộp vào Ăn uống
        tx(LocalDate.of(2026, 12, 4), -2_500_000, 3),
        tx(LocalDate.of(2026, 12, 5), -9_000_000, 3, exclude = true),
        tx(LocalDate.of(2026, 12, 6), 20_000_000, 4),
        tx(LocalDate.of(2026, 11, 3), -1_000_000, 1),
        tx(LocalDate.of(2026, 11, 20), -7_000_000, 3), // sau ngày 17 ⇒ ngoài kỳ so sánh của "tháng này"
    )

    @Test fun `nhom cha, ty trong, so voi cung ky thang truoc`() {
        val range = IncomeExpenseStats.range(StatsPeriod.THIS_MONTH, today, null)
        val previous = ExpenseBreakdown.previousRange(StatsPeriod.THIS_MONTH, range)
        assertEquals(DateRange(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 18)), previous)
        val shares = ExpenseBreakdown.of(txs, cats, range, zone, previous)
        assertEquals(listOf("Bố Mẹ", "Ăn uống"), shares.map { it.name })
        assertEquals(listOf(2_500_000L, 1_500_000L), shares.map { it.amount })
        assertEquals(62.5, shares[0].percent, 0.001)
        assertEquals(listOf(0L, 1_000_000L), shares.map { it.previous })
    }

    @Test fun `qua nhieu nhom thi gop Khac`() {
        val many = (10L..16L).mapIndexed { i, id -> tx(LocalDate.of(2026, 12, 1), -(i + 1) * 100_000L, id) }
        val shares = ExpenseBreakdown.of(many, cats, IncomeExpenseStats.range(StatsPeriod.THIS_MONTH, today, null), zone)
        assertEquals(ExpenseBreakdown.MAX_SLICES + 1, shares.size)
        assertTrue(shares.last().isOther)
        assertEquals(300_000L, shares.last().amount) // 100k + 200k nhỏ nhất
        assertEquals(100.0, shares.sumOf { it.percent }, 0.001)
        assertNull(shares.first().previous)
    }

    @Test fun `giao dich cua mot lat gom danh muc con, bo khoan khong tinh bao cao, moi nhat truoc`() {
        val range = IncomeExpenseStats.range(StatsPeriod.THIS_MONTH, today, null)
        val shares = ExpenseBreakdown.of(txs, cats, range, zone)
        val food = ExpenseBreakdown.transactionsOf(txs, cats, range, zone, shares.first { it.name == "Ăn uống" }, shares)
        assertEquals(listOf(-500_000L, -1_000_000L), food.map { it.amount })
        val parents = ExpenseBreakdown.transactionsOf(txs, cats, range, zone, shares.first { it.name == "Bố Mẹ" }, shares)
        assertEquals(listOf(-2_500_000L), parents.map { it.amount }) // khoản 9tr "không đưa vào báo cáo" bị loại
        assertEquals(shares.first { it.name == "Bố Mẹ" }.amount, -parents.sumOf { it.amount })
    }

    @Test fun `lat Khac gom cac nhom khong co lat rieng`() {
        val many = (10L..16L).mapIndexed { i, id -> tx(LocalDate.of(2026, 12, 1 + i), -(i + 1) * 100_000L, id) }
        val range = IncomeExpenseStats.range(StatsPeriod.THIS_MONTH, today, null)
        val shares = ExpenseBreakdown.of(many, cats, range, zone)
        val other = ExpenseBreakdown.transactionsOf(many, cats, range, zone, shares.last(), shares)
        assertEquals(listOf(-200_000L, -100_000L), other.map { it.amount })
        assertEquals(shares.last().amount, -other.sumOf { it.amount })
    }

    @Test fun `cac moc bo moc khong co chi tieu`() {
        val milestones = ExpenseBreakdown.milestones(txs, cats, today, zone)
        assertEquals(listOf("Tháng 12/2026", "Tháng 11/2026", "Quý 4/2026", "Năm 2026"), milestones.map { it.label })
        assertEquals("Bố Mẹ", milestones[1].largest?.name)
        assertEquals(12_000_000L, milestones[3].total)
        assertEquals(DateRange(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 12, 1)), milestones[1].range)
        assertNull(ExpenseBreakdown.previousRange(StatsPeriod.ALL, DateRange(today, today.plusDays(1))))
    }

    @Test fun `moc tung nam tu giao dich dau tien va tu dau den nay`() {
        val old = txs + tx(LocalDate.of(2024, 3, 5), -4_000_000, 3) + tx(LocalDate.of(2024, 6, 1), 10_000_000, 4)
        val milestones = ExpenseBreakdown.milestones(old, cats, today, zone)
        assertEquals(
            listOf("Tháng 12/2026", "Tháng 11/2026", "Quý 4/2026", "Năm 2026", "Năm 2024", "Từ đầu đến nay"),
            milestones.map { it.label }, // 2025 không có chi ⇒ bỏ
        )
        val all = milestones.last()
        assertEquals(DateRange(LocalDate.of(2024, 3, 5), today.plusDays(1)), all.range)
        assertEquals(16_000_000L, all.total)
        assertEquals(DateRange(LocalDate.of(2024, 1, 1), LocalDate.of(2025, 1, 1)), milestones[4].range)
    }

    @Test fun `thu nhap theo nhom va theo moc`() {
        val range = IncomeExpenseStats.range(StatsPeriod.THIS_MONTH, today, null)
        val shares = ExpenseBreakdown.of(txs, cats, range, zone, income = true)
        assertEquals(listOf("Lương" to 20_000_000L), shares.map { it.name to it.amount })
        val salary = ExpenseBreakdown.transactionsOf(txs, cats, range, zone, shares.first(), shares, income = true)
        assertEquals(listOf(20_000_000L), salary.map { it.amount })
        val milestones = ExpenseBreakdown.milestones(txs, cats, today, zone, income = true)
        assertEquals(listOf("Tháng 12/2026", "Quý 4/2026", "Năm 2026"), milestones.map { it.label })
    }
}
