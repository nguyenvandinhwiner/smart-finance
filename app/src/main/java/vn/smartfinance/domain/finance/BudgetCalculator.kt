package vn.smartfinance.domain.finance

import vn.smartfinance.domain.model.Budget
import vn.smartfinance.domain.model.BudgetPeriod
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.Transaction
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** Xanh: chi chậm hơn tiến độ ngày; Vàng: chi nhanh hơn mốc ngày hiện tại; Đỏ: vượt 100% hạn mức. */
enum class BudgetPace { ON_TRACK, AHEAD, OVER }

data class BudgetLine(
    val budgetId: Long?,
    /** null = ngân sách tổng của hồ sơ. */
    val category: Category?,
    val isChild: Boolean,
    val spent: Long,
    /** null = nhóm cha chưa đặt hạn mức (chỉ làm tiêu đề cho các danh mục con có ngân sách). */
    val limit: Long?,
    val pace: BudgetPace,
) {
    val remaining: Long? get() = limit?.let { it - spent }
}

data class CategorySpend(val category: Category, val spent: Long)

data class BudgetOverview(
    val month: YearMonth,
    val total: BudgetLine?,
    val lines: List<BudgetLine>,
    /** Nhóm cha có chi tiêu trong tháng nhưng chưa có ngân sách nào (gợi ý đặt). */
    val unbudgeted: List<CategorySpend>,
    /** Phần tháng đã trôi qua 0..1 (mũi tên chỉ ngày); tháng sau ⇒ 0, tháng trước ⇒ 1. */
    val timeFraction: Double,
)

/** Ngân sách tháng theo danh mục cha/con: chi của cha gồm cả các con. Thuần Kotlin, test trên JVM. */
object BudgetCalculator {

    fun build(
        budgets: List<Budget>,
        categories: List<Category>,
        transactions: List<Transaction>,
        month: YearMonth,
        today: LocalDate,
        zone: ZoneId,
    ): BudgetOverview {
        val elapsed = elapsedDays(month, today)
        val days = month.lengthOfMonth()
        val active = activeBudgets(budgets, month, zone)
        val spending = SpendingIndex(categories, transactions.filter { YearMonth.from(it.date(zone)) == month })
        val line = { budget: Budget?, category: Category?, child: Boolean, spent: Long ->
            BudgetLine(budget?.id, category, child, spent, budget?.limitAmount, pace(spent, budget?.limitAmount, elapsed, days))
        }
        val total = active[null]?.let { line(it, null, false, spending.total) }
        val lines = spending.parents.flatMap { parent ->
            val children = spending.childrenOf(parent.id).filter { active[it.id] != null }
                .map { line(active[it.id], it, true, spending.own(it.id)) }
            val parentBudget = active[parent.id]
            if (parentBudget == null && children.isEmpty()) emptyList()
            else listOf(line(parentBudget, parent, false, spending.ofGroup(parent.id))) + children
        }
        val budgeted = lines.mapNotNull { it.category?.let { c -> c.parentId ?: c.id } }.toSet()
        val unbudgeted = spending.parents.filter { it.id !in budgeted }
            .map { CategorySpend(it, spending.ofGroup(it.id)) }
            .filter { it.spent > 0 }
            .sortedByDescending { it.spent }
        return BudgetOverview(month, total, lines, unbudgeted, elapsed.toDouble() / days)
    }

    /** Tốc độ so với thời gian: spent/limit > elapsed/days (so sánh bằng Long, không làm tròn). */
    fun pace(spent: Long, limit: Long?, elapsedDays: Int, daysInMonth: Int): BudgetPace = when {
        limit == null || limit <= 0 -> BudgetPace.ON_TRACK
        spent > limit -> BudgetPace.OVER
        spent * daysInMonth > limit * elapsedDays -> BudgetPace.AHEAD
        else -> BudgetPace.ON_TRACK
    }

    fun elapsedDays(month: YearMonth, today: LocalDate): Int {
        val current = YearMonth.from(today)
        return when {
            month < current -> month.lengthOfMonth()
            month > current -> 0
            else -> today.dayOfMonth
        }
    }

    /** Mỗi danh mục (null = tổng) lấy ngân sách tháng có `startAt` gần nhất không sau cuối tháng. */
    private fun activeBudgets(budgets: List<Budget>, month: YearMonth, zone: ZoneId): Map<Long?, Budget> {
        val monthEnd = month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return budgets.filter { it.period == BudgetPeriod.MONTHLY && it.startAt < monthEnd && it.limitAmount > 0 }
            .groupBy { it.categoryId }
            .mapValues { (_, list) -> list.maxBy { it.startAt } }
    }
}

/** Tổng chi (dương) theo danh mục; nhóm = cha + các con. Bỏ giao dịch "Không đưa vào báo cáo". */
internal class SpendingIndex(categories: List<Category>, transactions: List<Transaction>) {
    private val byId = categories.associateBy { it.id }
    private val ownSpend: Map<Long, Long> = transactions
        .filter { !it.excludeFromReport && byId[it.categoryId]?.kind == CategoryKind.EXPENSE }
        .groupBy { it.categoryId }
        .mapValues { (_, list) -> -list.sumOf { it.amount } }
    private val expense = categories.filter { it.kind == CategoryKind.EXPENSE }

    val parents: List<Category> = expense.filter { it.parentId == null || byId[it.parentId] == null }.sortedBy { it.sortOrder }
    val total: Long = ownSpend.values.sum()

    fun childrenOf(parentId: Long): List<Category> = expense.filter { it.parentId == parentId }.sortedBy { it.sortOrder }
    fun own(categoryId: Long): Long = ownSpend[categoryId] ?: 0
    fun ofGroup(parentId: Long): Long = own(parentId) + childrenOf(parentId).sumOf { own(it.id) }
}

internal fun Transaction.date(zone: ZoneId): LocalDate = Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate()
