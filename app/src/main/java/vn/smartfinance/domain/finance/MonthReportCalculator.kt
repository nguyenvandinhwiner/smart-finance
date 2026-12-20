package vn.smartfinance.domain.finance

import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.Transaction
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** Một nhóm danh mục (theo nhóm cha) trong tháng: số tiền, tỉ trọng (0..100) và số tiền tháng trước (cùng kỳ nếu tháng đang dở). */
data class CategoryShare(val category: Category, val amount: Long, val percent: Double, val previous: Long)

/** Tổng theo nhãn tự do (ví, sự kiện): [key] là id ví hoặc tên sự kiện. */
data class LabelTotal(val key: String, val amount: Long, val count: Int)

data class MonthReport(
    val month: YearMonth,
    val income: Long,
    val expense: Long,
    val previousIncome: Long,
    val previousExpense: Long,
    /**
     * Tháng đang dở (vd mới qua 18 ngày): chi của tháng trước trong cùng số ngày đầu tháng (1–18), để so sánh công bằng;
     * null khi tháng đã trọn — khi đó so với cả tháng trước.
     */
    val previousSamePeriodExpense: Long? = null,
    /** Ngày đã qua trong tháng (tháng hiện tại tính tới hôm nay) — mẫu số của chi trung bình/ngày. */
    val daysElapsed: Int,
    val expenseByCategory: List<CategoryShare>,
    val incomeByCategory: List<CategoryShare>,
    /** Tổng chi theo thứ, chỉ số 0 = Thứ Hai … 6 = Chủ Nhật. */
    val weekdayExpense: List<Long>,
    val walletExpense: List<LabelTotal>,
    val eventExpense: List<LabelTotal>,
    val largestExpenses: List<Transaction>,
) {
    val net: Long get() = income - expense
    /** % thu nhập giữ lại được; null khi tháng không có thu. */
    val savingsRate: Double? get() = if (income > 0) net * 100.0 / income else null
    val averageDailyExpense: Long get() = if (daysElapsed > 0) expense / daysElapsed else 0
    /** Mốc so sánh: cùng kỳ tháng trước khi tháng đang dở, ngược lại cả tháng trước. */
    val comparedExpense: Long get() = previousSamePeriodExpense ?: previousExpense
    /** % chi tăng (+) / giảm (−) so với [comparedExpense]; null khi mốc so sánh không có chi. */
    val expenseChangePercent: Int? get() = if (comparedExpense > 0) ((expense - comparedExpense) * 100 / comparedExpense).toInt() else null
}

/** Báo cáo một tháng: tổng kết, cơ cấu thu/chi, thói quen theo thứ, theo ví, theo sự kiện, khoản chi lớn nhất. */
object MonthReportCalculator {
    const val TOP_EXPENSES = 5
    const val TOP_EVENTS = 5

    fun build(transactions: List<Transaction>, categories: List<Category>, month: YearMonth, today: LocalDate, zone: ZoneId): MonthReport {
        val flow = FlowClassifier(categories)
        val current = transactions.filter { YearMonth.from(it.date(zone)) == month }
        val previous = transactions.filter { YearMonth.from(it.date(zone)) == month.minusMonths(1) }
        val expenses = current.filter { flow.expense(it) > 0 }
        val days = daysElapsed(month, today)
        val running = days in 1 until month.lengthOfMonth()
        val compared = if (running) previous.filter { it.date(zone).dayOfMonth <= days } else previous
        return MonthReport(
            month = month,
            income = current.sumOf(flow::income),
            expense = current.sumOf(flow::expense),
            previousIncome = previous.sumOf(flow::income),
            previousExpense = previous.sumOf(flow::expense),
            previousSamePeriodExpense = if (running) compared.sumOf(flow::expense) else null,
            daysElapsed = days,
            expenseByCategory = shares(current, compared, categories, CategoryKind.EXPENSE, flow::expense),
            incomeByCategory = shares(current, compared, categories, CategoryKind.INCOME, flow::income),
            weekdayExpense = (1..7).map { day -> expenses.filter { it.date(zone).dayOfWeek.value == day }.sumOf(flow::expense) },
            walletExpense = totals(expenses, flow::expense) { it.walletId.toString() },
            eventExpense = totals(expenses, flow::expense) { it.event?.trim()?.takeIf(String::isNotEmpty) }.take(TOP_EVENTS),
            largestExpenses = expenses.sortedByDescending(flow::expense).take(TOP_EXPENSES),
        )
    }

    /** Tháng đã qua: đủ số ngày; tháng hiện tại: tới hôm nay; tháng tương lai: 0. */
    fun daysElapsed(month: YearMonth, today: LocalDate): Int = when {
        month < YearMonth.from(today) -> month.lengthOfMonth()
        month > YearMonth.from(today) -> 0
        else -> today.dayOfMonth
    }

    /** Gộp theo nhóm cha (danh mục con cộng vào cha), sắp giảm dần; tỉ trọng tính trên tổng của loại đó. */
    private fun shares(
        current: List<Transaction>,
        previous: List<Transaction>,
        categories: List<Category>,
        kind: CategoryKind,
        value: (Transaction) -> Long,
    ): List<CategoryShare> {
        val byId = categories.associateBy { it.id }
        val groupOf = { id: Long -> byId[id]?.parentId?.takeIf(byId::containsKey) ?: id }
        fun sumByGroup(list: List<Transaction>) = list.groupBy { groupOf(it.categoryId) }
            .mapValues { (_, txs) -> txs.sumOf(value) }.filterValues { it > 0 }
        val now = sumByGroup(current)
        val before = sumByGroup(previous)
        val total = now.values.sum().takeIf { it > 0 } ?: return emptyList()
        return now.entries.mapNotNull { (id, amount) ->
            byId[id]?.takeIf { it.kind == kind }?.let { CategoryShare(it, amount, amount * 100.0 / total, before[id] ?: 0) }
        }.sortedByDescending { it.amount }
    }

    private fun totals(list: List<Transaction>, value: (Transaction) -> Long, key: (Transaction) -> String?): List<LabelTotal> =
        list.mapNotNull { tx -> key(tx)?.let { it to tx } }
            .groupBy({ it.first }, { it.second })
            .map { (k, txs) -> LabelTotal(k, txs.sumOf(value), txs.size) }
            .sortedByDescending { it.amount }
}
