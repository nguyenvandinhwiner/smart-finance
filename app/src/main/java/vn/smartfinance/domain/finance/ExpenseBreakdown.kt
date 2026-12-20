package vn.smartfinance.domain.finance

import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.Transaction
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Một lát của biểu đồ tròn: nhóm chi (danh mục cha), số tiền, tỷ trọng; [previous] = cùng nhóm ở kỳ so sánh. */
data class GroupShare(val name: String, val amount: Long, val percent: Double, val previous: Long? = null) {
    val isOther: Boolean get() = name == ExpenseBreakdown.OTHER
}

/** Cơ cấu chi của một mốc thời gian (Tháng này, Quý này, Năm nay…) để so sánh nhiều biểu đồ tròn cạnh nhau. */
data class MilestoneBreakdown(val label: String, val total: Long, val shares: List<GroupShare>, val range: DateRange) {
    val largest: GroupShare? get() = shares.firstOrNull { !it.isOther }
}

/**
 * Cơ cấu chi tiêu (hoặc thu nhập khi `income = true`) theo nhóm cha cho biểu đồ tròn ở màn Thống kê Thu – Chi. Kotlin thuần.
 */
object ExpenseBreakdown {
    const val OTHER = "Khác"
    const val MAX_SLICES = 5

    /** Nhóm chi (thu khi [income]) trong [range], lớn trước; quá [MAX_SLICES] nhóm thì phần còn lại gộp "Khác". */
    fun of(
        txs: List<Transaction>, categories: List<Category>, range: DateRange, zone: ZoneId, previous: DateRange? = null, income: Boolean = false,
    ): List<GroupShare> {
        val now = totals(txs, categories, range, zone, income)
        val total = now.values.sum().takeIf { it > 0 } ?: return emptyList()
        val before = previous?.let { totals(txs, categories, it, zone, income) }
        val ranked = now.entries.sortedByDescending { it.value }
        val head = ranked.take(MAX_SLICES).map { (name, amount) -> GroupShare(name, amount, amount * 100.0 / total, before?.let { it[name] ?: 0 }) }
        val rest = ranked.drop(MAX_SLICES)
        if (rest.isEmpty()) return head
        val restAmount = rest.sumOf { it.value }
        val restBefore = before?.let { b -> b.filterKeys { k -> head.none { it.name == k } }.values.sum() }
        return head + GroupShare(OTHER, restAmount, restAmount * 100.0 / total, restBefore)
    }

    /** Kỳ so sánh cùng độ dài ngay trước [range]; null với "Tất cả". */
    fun previousRange(period: StatsPeriod, range: DateRange): DateRange? = when (period) {
        StatsPeriod.ALL -> null
        StatsPeriod.THIS_MONTH -> DateRange(range.from.minusMonths(1), range.toExclusive.minusMonths(1))
        StatsPeriod.THIS_QUARTER -> DateRange(range.from.minusMonths(QUARTER), range.toExclusive.minusMonths(QUARTER))
        StatsPeriod.THIS_YEAR -> DateRange(range.from.minusYears(1), range.toExclusive.minusYears(1))
        StatsPeriod.CUSTOM -> ChronoUnit.DAYS.between(range.from, range.toExclusive).let { DateRange(range.from.minusDays(it), range.from) }
    }

    /**
     * Các mốc để so sánh: tháng này, tháng trước, quý này, từng năm từ năm nay lùi về năm của giao dịch đầu tiên,
     * và "Từ đầu đến nay" khi dữ liệu trải qua nhiều năm. Bỏ mốc không có chi (thu khi [income]).
     */
    fun milestones(
        txs: List<Transaction>, categories: List<Category>, today: LocalDate, zone: ZoneId, income: Boolean = false,
    ): List<MilestoneBreakdown> = spans(txs, today, zone).mapNotNull { (label, range) ->
        val shares = of(txs, categories, range, zone, income = income)
        shares.takeIf { it.isNotEmpty() }?.let { MilestoneBreakdown(label, it.sumOf { s -> s.amount }, it, range) }
    }

    private fun spans(txs: List<Transaction>, today: LocalDate, zone: ZoneId): List<Pair<String, DateRange>> {
        val month = today.withDayOfMonth(1)
        val year = today.withDayOfYear(1)
        val quarter = month.withMonth((today.monthValue - 1) / 3 * 3 + 1)
        val end = today.plusDays(1)
        val last = month.minusMonths(1)
        val first = txs.minOfOrNull { it.date(zone) }?.coerceAtMost(today) ?: today
        val years = (today.year downTo first.year).map { y ->
            val from = LocalDate.of(y, 1, 1)
            "Năm $y" to DateRange(from, if (y == today.year) end else from.plusYears(1))
        }
        val all = ("Từ đầu đến nay" to DateRange(first, end)).takeIf { first.year < today.year }
        return listOf(
            "Tháng ${today.monthValue}/${today.year}" to DateRange(month, end),
            "Tháng ${last.monthValue}/${last.year}" to DateRange(last, month),
            "Quý ${(today.monthValue - 1) / 3 + 1}/${today.year}" to DateRange(quarter, end),
        ) + years + listOfNotNull(all)
    }

    /**
     * Khoản chi tạo nên lát [share] trong [range], mới nhất trước. Lát "Khác" = mọi nhóm không có lát riêng trong [shares]
     * (gồm cả giao dịch không rõ danh mục).
     */
    fun transactionsOf(
        txs: List<Transaction>, categories: List<Category>, range: DateRange, zone: ZoneId, share: GroupShare, shares: List<GroupShare>,
        income: Boolean = false,
    ): List<Transaction> {
        val value = valueOf(categories, income)
        val groupOf = groupNamer(categories)
        val named = shares.filterNot { it.isOther }.map { it.name }.toSet()
        return txs.filter { it.date(zone) in range && value(it) > 0 }
            .filter { tx -> groupOf(tx).let { if (share.isOther) it !in named else it == share.name } }
            .sortedByDescending { it.timestamp }
    }

    private fun totals(txs: List<Transaction>, categories: List<Category>, range: DateRange, zone: ZoneId, income: Boolean): Map<String, Long> {
        val value = valueOf(categories, income)
        return txs.filter { it.date(zone) in range }
            .groupBy(groupNamer(categories))
            .mapValues { (_, list) -> list.sumOf(value) }
            .filterValues { it > 0 }
    }

    /** Số tiền dương của giao dịch theo chiều đang xem: chi tiêu hoặc thu nhập (bỏ khoản "không đưa vào báo cáo"). */
    private fun valueOf(categories: List<Category>, income: Boolean): (Transaction) -> Long =
        FlowClassifier(categories).let { flow -> if (income) flow::income else flow::expense }

    /** Tên nhóm cha của giao dịch (danh mục con tính vào cha); không rõ danh mục = "Khác". */
    private fun groupNamer(categories: List<Category>): (Transaction) -> String {
        val byId = categories.associateBy { it.id }
        return { tx -> byId[tx.categoryId]?.let { c -> c.parentId?.let(byId::get) ?: c }?.name ?: OTHER }
    }

    private const val QUARTER = 3L
}
