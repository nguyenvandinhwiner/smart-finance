package vn.smartfinance.domain.finance

import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.Transaction
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** Dự báo chi cả năm theo tốc độ chi bình quân từ đầu năm; so với cùng kỳ năm trước. */
data class YearForecast(
    val year: Int,
    val spentToDate: Long,
    val forecast: Long,
    val lastYearSamePeriod: Long,
    val lastYearTotal: Long,
    /** % tăng (+) / giảm (−) so với cùng kỳ năm trước; null khi năm trước chưa có chi tiêu. */
    val changePercent: Int?,
)

/** Mức đậm 0..4 (0 = không chi) theo tỉ lệ với ngày chi nhiều nhất trong tháng. */
data class HeatDay(val date: LocalDate, val spent: Long, val level: Int)

data class SpendingHeatmap(val month: YearMonth, val days: List<HeatDay>, val maxSpent: Long)

/** Thu – chi của hồ sơ: chỉ danh mục INCOME/EXPENSE, bỏ giao dịch "Không đưa vào báo cáo". */
internal class FlowClassifier(categories: List<Category>) {
    private val kinds = categories.associate { it.id to it.kind }

    fun expense(tx: Transaction): Long =
        if (!tx.excludeFromReport && kinds[tx.categoryId] == CategoryKind.EXPENSE) -tx.amount else 0

    fun income(tx: Transaction): Long =
        if (!tx.excludeFromReport && kinds[tx.categoryId] == CategoryKind.INCOME) tx.amount else 0
}

object ReportCalculator {

    const val HEAT_LEVELS = 4

    fun yearForecast(transactions: List<Transaction>, categories: List<Category>, year: Int, today: LocalDate, zone: ZoneId): YearForecast {
        val flow = FlowClassifier(categories)
        val start = LocalDate.of(year, 1, 1)
        val daysInYear = start.lengthOfYear()
        val elapsed = when {
            year < today.year -> daysInYear
            year > today.year -> 0
            else -> today.dayOfYear
        }
        val spentByDate = transactions.groupBy { it.date(zone) }.mapValues { (_, list) -> list.sumOf(flow::expense) }
        fun spent(from: LocalDate, toInclusive: LocalDate) = spentByDate.filterKeys { it in from..toInclusive }.values.sum()
        val spentToDate = if (elapsed == 0) 0 else spent(start, start.plusDays(elapsed - 1L))
        val lastStart = start.minusYears(1)
        val lastSame = if (elapsed == 0) 0 else spent(lastStart, lastStart.plusDays(elapsed - 1L).coerceAtMost(lastStart.plusYears(1).minusDays(1)))
        val lastTotal = spent(lastStart, start.minusDays(1))
        return YearForecast(
            year = year,
            spentToDate = spentToDate,
            forecast = if (elapsed == 0) 0 else spentToDate * daysInYear / elapsed,
            lastYearSamePeriod = lastSame,
            lastYearTotal = lastTotal,
            changePercent = if (lastSame > 0) ((spentToDate - lastSame) * 100 / lastSame).toInt() else null,
        )
    }

    fun heatmap(transactions: List<Transaction>, categories: List<Category>, month: YearMonth, zone: ZoneId): SpendingHeatmap {
        val flow = FlowClassifier(categories)
        val byDay = transactions.groupBy { it.date(zone) }
            .filterKeys { YearMonth.from(it) == month }
            .mapValues { (_, list) -> list.sumOf(flow::expense).coerceAtLeast(0) }
        val max = byDay.values.maxOrNull() ?: 0
        val days = (1..month.lengthOfMonth()).map { d ->
            val date = month.atDay(d)
            val spent = byDay[date] ?: 0
            HeatDay(date, spent, level(spent, max))
        }
        return SpendingHeatmap(month, days, max)
    }

    /** Làm tròn lên để ngày chi ít vẫn có màu nhạt nhất (1), ngày nhiều nhất = [HEAT_LEVELS]. */
    fun level(spent: Long, max: Long): Int = when {
        spent <= 0 || max <= 0 -> 0
        else -> ((spent * HEAT_LEVELS + max - 1) / max).toInt().coerceIn(1, HEAT_LEVELS)
    }
}
