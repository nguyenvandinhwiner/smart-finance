package vn.smartfinance.domain.finance

import vn.smartfinance.domain.ai.advice.AdviceInput
import vn.smartfinance.domain.ai.advice.CategoryStat
import vn.smartfinance.domain.ai.advice.NoteSample
import vn.smartfinance.domain.model.Budget
import vn.smartfinance.domain.model.BudgetPeriod
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.Transaction
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

/**
 * Số liệu đầu vào cho Gợi ý danh mục & ngân sách (D100): [MONTHS] tháng trọn vẹn gần nhất (không tính tháng đang chạy;
 * chưa có tháng trọn vẹn nào thì dùng tháng hiện tại). Chỉ danh mục Chi/Thu, bỏ "Không đưa vào báo cáo".
 * Trung bình chia cho số tháng thực sự có giao dịch để người mới dùng không bị chia nhỏ sai.
 */
object AdviceStats {
    const val MONTHS = 3
    const val NOTES_PER_CATEGORY = 15
    private const val MAX_NOTE_LENGTH = 60

    fun build(
        transactions: List<Transaction>,
        categories: List<Category>,
        budgets: List<Budget>,
        current: YearMonth,
        zone: ZoneId,
    ): AdviceInput {
        val byId = categories.associateBy { it.id }
        val relevant = transactions.filter { !it.excludeFromReport && byId[it.categoryId]?.kind?.isFlow() == true }
        val window = window(relevant, current, zone)
        val inWindow = relevant.filter { YearMonth.from(Instant.ofEpochMilli(it.timestamp).atZone(zone)) in window }
        val months = inWindow.map { YearMonth.from(Instant.ofEpochMilli(it.timestamp).atZone(zone)) }.distinct().size.coerceAtLeast(1)
        val own = inWindow.groupBy { it.categoryId }
        val limits = budgets.filter { it.period == BudgetPeriod.MONTHLY && it.categoryId != null }.associate { it.categoryId to it.limitAmount }
        val visible = categories.filter { !it.hidden && it.kind.isFlow() }
        val stats = visible.map { c ->
            val list = own[c.id].orEmpty()
            val children = visible.filter { it.parentId == c.id }
            val groupTotal = list.sumOf { kotlin.math.abs(it.amount) } + children.sumOf { ch -> own[ch.id].orEmpty().sumOf { kotlin.math.abs(it.amount) } }
            CategoryStat(
                name = c.name,
                parent = c.parentId?.let { byId[it]?.name },
                kind = c.kind,
                monthlyAverage = list.sumOf { kotlin.math.abs(it.amount) } / months,
                groupAverage = if (c.parentId == null) groupTotal / months else 0,
                transactionCount = list.size,
                budget = limits[c.id],
                notes = samples(list),
            )
        }
        fun total(kind: CategoryKind) = inWindow.filter { byId[it.categoryId]?.kind == kind }.sumOf { kotlin.math.abs(it.amount) } / months
        return AdviceInput(months, total(CategoryKind.INCOME), total(CategoryKind.EXPENSE), stats)
    }

    /** Ghi chú hay gặp nhất (gộp theo dạng không dấu), cắt ngắn; giữ cách viết gặp đầu tiên. */
    fun samples(transactions: List<Transaction>): List<NoteSample> =
        transactions.mapNotNull { it.note?.trim()?.replace(SPACES, " ")?.takeIf(String::isNotEmpty) }
            .groupBy { TransactionFilters.normalize(it) }
            .map { (_, same) -> NoteSample(same.first().take(MAX_NOTE_LENGTH), same.size) }
            .sortedByDescending { it.count }
            .take(NOTES_PER_CATEGORY)

    private fun window(transactions: List<Transaction>, current: YearMonth, zone: ZoneId): Set<YearMonth> {
        val full = (1..MONTHS).map { current.minusMonths(it.toLong()) }.toSet()
        val hasFull = transactions.any { YearMonth.from(Instant.ofEpochMilli(it.timestamp).atZone(zone)) in full }
        return if (hasFull) full else setOf(current)
    }

    private fun CategoryKind.isFlow() = this == CategoryKind.EXPENSE || this == CategoryKind.INCOME

    private val SPACES = Regex("\\s+")
}
