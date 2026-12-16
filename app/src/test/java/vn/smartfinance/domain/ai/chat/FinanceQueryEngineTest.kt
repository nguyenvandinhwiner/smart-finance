package vn.smartfinance.domain.ai.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.smartfinance.domain.finance.DebtBookBuilder
import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.Transaction
import java.time.LocalDate
import java.time.ZoneOffset

class FinanceQueryEngineTest {
    private val zone = ZoneOffset.ofHours(7)
    private val today = LocalDate.of(2026, 12, 17)
    private val categories = listOf(
        cat(1, "Công Việc", CategoryKind.EXPENSE),
        cat(2, "In ấn", CategoryKind.EXPENSE, parent = 1),
        cat(3, "Ăn Uống", CategoryKind.EXPENSE),
        cat(4, "Lương", CategoryKind.INCOME),
        cat(5, "Cho Vay", CategoryKind.LEND),
        cat(6, "Thu Nợ", CategoryKind.COLLECT_DEBT),
    )
    private val txs = listOf(
        tx(1, -300_000, today.withDayOfMonth(2)),
        tx(2, -200_000, today.withDayOfMonth(3)),
        tx(3, -1_000_000, today.withDayOfMonth(4)),
        tx(1, -999_000, today.minusMonths(1)),
        tx(3, -50_000, today.withDayOfMonth(5)).copy(excludeFromReport = true),
        tx(4, 10_000_000, today.withDayOfMonth(1)),
        tx(4, 10_000_000, today.minusMonths(1)),
        tx(3, -6_000_000, today.minusMonths(1)),
        tx(5, -500_000, today.minusMonths(2), person = "Toàn"),
        tx(5, -300_000, today.minusMonths(1), person = "toàn"),
        tx(6, 100_000, today.withDayOfMonth(6), person = "Toàn"),
    )
    private val debts = DebtBookBuilder.build(txs, categories.associateBy { it.id }, mapOf(1L to AccountType.WALLET))
    private val data = ChatData(txs, categories, debts, netWorth = 50_000_000, invested = 20_000_000)

    private fun run(metric: ChatMetric, period: ChatPeriod = ChatPeriod(ChatPeriodKind.THIS_MONTH), category: String? = null, person: String? = null) =
        FinanceQueryEngine.run(ChatQuery(metric, period, category, person), data, today, zone)

    @Test fun `spending for a parent category includes its children and skips excluded`() {
        val facts = run(ChatMetric.SPENDING, category = "Công Việc")
        assertTrue(facts.answer, facts.answer.contains("500.000"))
        assertTrue(facts.lines.contains("Số giao dịch: 2"))
        assertTrue(run(ChatMetric.SPENDING).lines.any { it.contains("1.500.000") })
    }

    @Test fun `debt by person sums every loan regardless of honorific or case`() {
        val facts = run(ChatMetric.DEBT, ChatPeriod(ChatPeriodKind.ALL_TIME), person = "anh Toàn")
        assertTrue(facts.found)
        assertTrue(facts.answer, facts.answer.contains("700.000"))
        assertFalse(run(ChatMetric.DEBT, person = "Hùng").found)
    }

    @Test fun `saving rate over two months`() {
        val facts = run(ChatMetric.SAVING_RATE, ChatPeriod(ChatPeriodKind.LAST_N_MONTHS, 2))
        // thu 20tr, chi 1,5tr + 0,999tr + 6tr = 8,499tr ⇒ 57,5%
        assertTrue(facts.answer, facts.answer.contains("57,5%"))
    }

    @Test fun `top spending and unknown`() {
        val top = run(ChatMetric.TOP_SPENDING, ChatPeriod(ChatPeriodKind.LAST_N_MONTHS, 2))
        assertTrue(top.lines.first { it.startsWith("1.") || it.contains("Ăn Uống") }.contains("Ăn Uống"))
        val unknown = run(ChatMetric.UNKNOWN)
        assertFalse(unknown.found)
        assertEquals(FinanceQueryEngine.HELP, unknown.answer)
    }

    @Test fun `period ranges`() {
        val tomorrow = today.plusDays(1)
        assertEquals(LocalDate.of(2026, 12, 1) to tomorrow, ChatPeriod(ChatPeriodKind.THIS_MONTH).range(today))
        assertEquals(LocalDate.of(2026, 7, 1) to tomorrow, ChatPeriod(ChatPeriodKind.LAST_N_MONTHS, 6).range(today))
        assertEquals(LocalDate.of(2025, 1, 1) to LocalDate.of(2026, 1, 1), ChatPeriod(ChatPeriodKind.LAST_YEAR).range(today))
    }

    private fun cat(id: Long, name: String, kind: CategoryKind, parent: Long? = null) =
        Category(id = id, profileId = 1, parentId = parent, name = name, kind = kind, color = "#0", icon = "x")

    private fun tx(categoryId: Long, amount: Long, date: LocalDate, person: String? = null) = Transaction(
        profileId = 1, timestamp = date.atTime(12, 0).toInstant(zone).toEpochMilli(), amount = amount, walletId = 1,
        categoryId = categoryId, personName = person,
    )
}
