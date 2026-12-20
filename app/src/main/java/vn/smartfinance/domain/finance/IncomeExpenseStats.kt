package vn.smartfinance.domain.finance

import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.Transaction
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** Khoảng ngày [from, toExclusive). */
data class DateRange(val from: LocalDate, val toExclusive: LocalDate) {
    operator fun contains(date: LocalDate): Boolean = date >= from && date < toExclusive
}

data class PeriodTotals(val label: String, val income: Long, val expense: Long) {
    val saving: Long get() = income - expense
    /** (thu − chi) / thu, null khi không có thu. */
    val savingRate: Double? get() = if (income > 0) saving * 100.0 / income else null
}

/** Tháng thu/chi nhiều nhất và các nhóm đóng góp lớn nhất tháng đó. */
data class MonthExtreme(val month: YearMonth, val amount: Long, val topGroups: List<String>)

data class SourceShare(val name: String, val amount: Long, val percent: Double)

enum class StatsPeriod { THIS_MONTH, THIS_QUARTER, THIS_YEAR, ALL, CUSTOM }

/** Màn "Thống Kê Thu - Chi": bảng mốc thời gian, kỷ lục, nguồn thu. Chi gom theo nhóm cha; thu theo từng danh mục (thường chỉ có một nhóm cha "Thu Nhập"). */
object IncomeExpenseStats {
    const val TOP_GROUPS = 2

    fun range(period: StatsPeriod, today: LocalDate, first: LocalDate?, custom: DateRange? = null): DateRange {
        val month = today.withDayOfMonth(1)
        val end = today.plusDays(1)
        return when (period) {
            StatsPeriod.THIS_MONTH -> DateRange(month, end)
            StatsPeriod.THIS_QUARTER -> DateRange(month.withMonth((today.monthValue - 1) / 3 * 3 + 1), end)
            StatsPeriod.THIS_YEAR -> DateRange(today.withDayOfYear(1), end)
            StatsPeriod.ALL -> DateRange(minOf(first ?: today, today), end)
            StatsPeriod.CUSTOM -> custom ?: DateRange(month, end)
        }
    }

    /** Tháng này, quý này, năm nay (đến nay) và tối đa [previousYears] năm trước có dữ liệu. */
    fun summary(txs: List<Transaction>, categories: List<Category>, today: LocalDate, zone: ZoneId, previousYears: Int = 2): List<PeriodTotals> {
        val q = (today.monthValue - 1) / 3 + 1
        val rows = mutableListOf(
            totals("Tháng ${today.monthValue}/${today.year}", txs, categories, range(StatsPeriod.THIS_MONTH, today, null), zone),
            totals("Quý $q/${today.year}", txs, categories, range(StatsPeriod.THIS_QUARTER, today, null), zone),
            totals("Năm ${today.year} (đến nay)", txs, categories, range(StatsPeriod.THIS_YEAR, today, null), zone),
        )
        val firstYear = txs.minOfOrNull { it.date(zone).year } ?: today.year
        for (year in (today.year - 1) downTo maxOf(firstYear, today.year - previousYears)) {
            rows += totals("Năm $year", txs, categories, DateRange(LocalDate.of(year, 1, 1), LocalDate.of(year + 1, 1, 1)), zone)
        }
        return rows
    }

    fun totals(label: String, txs: List<Transaction>, categories: List<Category>, range: DateRange, zone: ZoneId): PeriodTotals {
        val flow = FlowClassifier(categories)
        val inRange = txs.filter { it.date(zone) in range }
        return PeriodTotals(label, inRange.sumOf(flow::income), inRange.sumOf(flow::expense))
    }

    fun highestIncomeMonth(txs: List<Transaction>, categories: List<Category>, range: DateRange, zone: ZoneId): MonthExtreme? =
        extreme(txs, categories, range, zone, byParent = false) { flow, tx -> flow.income(tx) }

    fun highestExpenseMonth(txs: List<Transaction>, categories: List<Category>, range: DateRange, zone: ZoneId): MonthExtreme? =
        extreme(txs, categories, range, zone, byParent = true) { flow, tx -> flow.expense(tx) }

    /** Nguồn thu theo từng danh mục, lớn trước. */
    fun incomeSources(txs: List<Transaction>, categories: List<Category>, range: DateRange, zone: ZoneId): List<SourceShare> {
        val flow = FlowClassifier(categories)
        val grouped = groupTotals(txs.filter { it.date(zone) in range }, categories, byParent = false) { flow.income(it) }
        val total = grouped.sumOf { it.second }.takeIf { it > 0 } ?: return emptyList()
        return grouped.map { (name, amount) -> SourceShare(name, amount, amount * 100.0 / total) }
    }

    private fun extreme(
        txs: List<Transaction>,
        categories: List<Category>,
        range: DateRange,
        zone: ZoneId,
        byParent: Boolean,
        value: (FlowClassifier, Transaction) -> Long,
    ): MonthExtreme? {
        val flow = FlowClassifier(categories)
        val byMonth = txs.filter { it.date(zone) in range }.groupBy { YearMonth.from(it.date(zone)) }
        val (month, list) = byMonth.maxByOrNull { (_, l) -> l.sumOf { value(flow, it) } } ?: return null
        val amount = list.sumOf { value(flow, it) }.takeIf { it > 0 } ?: return null
        val top = groupTotals(list, categories, byParent) { value(flow, it) }.take(TOP_GROUPS).map { it.first }
        return MonthExtreme(month, amount, top)
    }

    /** Tổng theo tên nhóm cha (hoặc danh mục khi [byParent] = false), lớn trước, chỉ giữ nhóm dương. */
    private fun groupTotals(txs: List<Transaction>, categories: List<Category>, byParent: Boolean, value: (Transaction) -> Long): List<Pair<String, Long>> {
        val byId = categories.associateBy { it.id }
        val groupOf = { id: Long -> (if (byParent) byId[id]?.parentId?.let(byId::get) else null) ?: byId[id] }
        return txs.groupBy { groupOf(it.categoryId)?.name ?: OTHER }
            .map { (name, list) -> name to list.sumOf(value) }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
    }

    private const val OTHER = "Khác"
}
