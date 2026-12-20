package vn.smartfinance.domain.finance

import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.Transaction
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

enum class ReportGranularity { MONTH, QUARTER, YEAR }

/** Một cột: thu, chi và phần chi theo các danh mục hàng đầu ([CashflowReport.categories], phần tử cuối = "Còn lại"). */
data class FlowBucket(val label: String, val start: LocalDate, val income: Long, val expense: Long, val stack: List<Long>)

data class CashflowReport(
    val granularity: ReportGranularity,
    val buckets: List<FlowBucket>,
    /** Danh mục chi lớn nhất trong cả khoảng (theo nhóm cha hoặc danh mục con). */
    val categories: List<Category>,
    /** Tổng chi theo [categories] + "Còn lại" ở cuối. */
    val categoryTotals: List<Long>,
)

data class NetWorthPoint(val label: String, val end: LocalDate, val value: Long)

/** Cột Thu – Chi, xu hướng danh mục và lịch sử Tài Sản Ròng. Thuần Kotlin, test trên JVM. */
object TrendCalculator {

    const val TOP_CATEGORIES = 5
    private const val MAX_YEARS = 6
    private const val MAX_MONTH_POINTS = 60

    fun cashflow(
        transactions: List<Transaction>,
        categories: List<Category>,
        granularity: ReportGranularity,
        year: Int,
        byParent: Boolean,
        zone: ZoneId,
    ): CashflowReport {
        val flow = FlowClassifier(categories)
        val byId = categories.associateBy { it.id }
        val groupOf = { id: Long -> if (byParent) byId[id]?.parentId?.takeIf(byId::containsKey) ?: id else id }
        val ranges = buckets(granularity, year, transactions.minOfOrNull { it.date(zone).year } ?: year)
        val grouped = ranges.map { (_, from, to) -> transactions.filter { it.date(zone).let { d -> d >= from && d < to } } }
        val spendByGroup = grouped.flatten().groupBy { groupOf(it.categoryId) }
            .mapValues { (_, list) -> list.sumOf(flow::expense) }.filterValues { it > 0 }
        val top = spendByGroup.entries.sortedByDescending { it.value }.take(TOP_CATEGORIES).mapNotNull { byId[it.key] }
        val topIds = top.map { it.id }
        val result = ranges.zip(grouped) { (label, from, _), txs ->
            val expense = txs.sumOf(flow::expense)
            val perTop = topIds.map { id -> txs.filter { groupOf(it.categoryId) == id }.sumOf(flow::expense).coerceAtLeast(0) }
            FlowBucket(label, from, txs.sumOf(flow::income), expense, perTop + (expense - perTop.sum()).coerceAtLeast(0))
        }
        val totals = topIds.map { spendByGroup[it] ?: 0 }
        return CashflowReport(granularity, result, top, totals + (result.sumOf { it.expense } - totals.sum()).coerceAtLeast(0))
    }

    private fun buckets(granularity: ReportGranularity, year: Int, firstYear: Int): List<Triple<String, LocalDate, LocalDate>> {
        val start = LocalDate.of(year, 1, 1)
        return when (granularity) {
            ReportGranularity.MONTH -> (0 until 12).map { Triple("T${it + 1}", start.plusMonths(it.toLong()), start.plusMonths(it + 1L)) }
            ReportGranularity.QUARTER -> (0 until 4).map { Triple("Q${it + 1}", start.plusMonths(it * 3L), start.plusMonths(it * 3L + 3)) }
            ReportGranularity.YEAR -> (maxOf(firstYear, year - MAX_YEARS + 1)..year).map {
                Triple(it.toString(), LocalDate.of(it, 1, 1), LocalDate.of(it + 1, 1, 1))
            }
        }
    }

    /**
     * Tài Sản Ròng cuối mỗi kỳ, tính lùi từ giá trị hiện tại: NW(t) = NW(nay) − Σ ảnh hưởng của giao dịch sau t.
     * Giao dịch nợ ở ví thật không đổi tài sản ròng (tiền ra ví = khoản phải thu tăng), nên được bỏ qua;
     * giao dịch trong sổ nợ (DEBT_BOOK) và mọi giao dịch khác thì có. [current] chưa gồm đầu tư; phần đầu tư mỗi kỳ
     * cộng thêm theo [InvestmentHistory] nên kỳ cuối = Tổng Tài Sản Ròng (gồm đầu tư, trừ nợ).
     */
    fun netWorthHistory(
        current: Long,
        transactions: List<Transaction>,
        categories: List<Category>,
        accounts: List<Account>,
        granularity: ReportGranularity,
        today: LocalDate,
        zone: ZoneId,
        holdings: List<Holding> = emptyList(),
        monthEnd: Map<YearMonth, Long> = emptyMap(),
    ): List<NetWorthPoint> {
        val sales = InvestmentHistory.sales(transactions, categories, zone)
        val investedAt = { end: LocalDate -> InvestmentHistory.valueAt(end, today, holdings, sales, zone, monthEnd) }
        if (transactions.isEmpty()) return listOf(NetWorthPoint(label(today, granularity), today, current + investedAt(today)))
        val kinds = categories.associate { it.id to it.kind }
        val types = accounts.associate { it.id to it.type }
        val effect = { tx: Transaction ->
            if (kinds[tx.categoryId]?.isDebt == true && types[tx.walletId] != AccountType.DEBT_BOOK) 0L else tx.amount
        }
        val ends = periodEnds(transactions.minOf { it.date(zone) }, today, granularity)
        val sorted = transactions.map { it.date(zone) to effect(it) }.sortedByDescending { it.first }
        var value = current
        var index = 0
        return ends.reversed().map { end ->
            while (index < sorted.size && sorted[index].first > end) value -= sorted[index++].second
            NetWorthPoint(label(end, granularity), end, value + investedAt(end))
        }.reversed()
    }

    /** Ngày cuối mỗi tháng/năm từ kỳ đầu tiên có dữ liệu; kỳ hiện tại kết thúc ở [today]. */
    private fun periodEnds(first: LocalDate, today: LocalDate, granularity: ReportGranularity): List<LocalDate> {
        val step: (LocalDate) -> LocalDate = if (granularity == ReportGranularity.YEAR) { d -> d.plusYears(1) } else { d -> d.plusMonths(1) }
        var cursor = if (granularity == ReportGranularity.YEAR) first.withDayOfYear(1) else first.withDayOfMonth(1)
        val ends = mutableListOf<LocalDate>()
        while (cursor <= today) {
            ends += step(cursor).minusDays(1).coerceAtMost(today)
            cursor = step(cursor)
        }
        return if (granularity == ReportGranularity.YEAR) ends else ends.takeLast(MAX_MONTH_POINTS)
    }

    private fun label(date: LocalDate, granularity: ReportGranularity): String =
        if (granularity == ReportGranularity.YEAR) date.year.toString() else "${date.monthValue}/${date.year % 100}"
}
