package vn.smartfinance.domain.finance

import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.Transaction
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** Mốc thời gian của biểu đồ Thu – Chi ở Báo cáo tháng. */
enum class TimelineScale {
    /** Từng ngày của tháng đang xem. */
    DAY,

    /** Các tuần của tháng: 1–7, 8–14, 15–21, 22–28, 29–cuối tháng. */
    WEEK,

    /** [FlowTimeline.MONTHS_BACK] tháng gần nhất, kết thúc ở tháng đang xem. */
    MONTH,
}

/** Một mốc: [label] ngắn cho trục ngang, [title] đầy đủ cho dòng chi tiết khi chạm. */
data class FlowPoint(val label: String, val title: String, val income: Long, val expense: Long) {
    /** % thu nhập giữ lại = (thu − chi) / thu; âm khi chi vượt thu; null khi không có thu. */
    val savingRate: Double? get() = FlowTimeline.savingRate(income, expense)
}

/** Thu – Chi theo mốc thời gian, cùng quy ước với [ReportCalculator] (bỏ khoản "không đưa vào báo cáo", chuyển khoản, nợ). */
object FlowTimeline {
    const val MONTHS_BACK = 12

    fun savingRate(income: Long, expense: Long): Double? = if (income > 0) (income - expense) * 100.0 / income else null

    /** Tỷ lệ tiết kiệm của cả dãy mốc (tổng thu, tổng chi). */
    fun savingRate(points: List<FlowPoint>): Double? = savingRate(points.sumOf { it.income }, points.sumOf { it.expense })
    private const val WEEK_DAYS = 7L

    fun build(transactions: List<Transaction>, categories: List<Category>, month: YearMonth, scale: TimelineScale, zone: ZoneId): List<FlowPoint> {
        val flow = FlowClassifier(categories)
        val spans = spans(month, scale)
        val first = spans.first().start
        val last = spans.last().end
        val inRange = transactions.map { it to Instant.ofEpochMilli(it.timestamp).atZone(zone).toLocalDate() }
            .filter { (_, date) -> date >= first && date < last }
        return spans.map { s ->
            val txs = inRange.filter { (_, date) -> date >= s.start && date < s.end }.map { it.first }
            FlowPoint(s.label, s.title, txs.sumOf(flow::income), txs.sumOf(flow::expense))
        }
    }

    /** Cột/điểm của biểu đồ năm (theo tháng/quý/năm) dùng chung biểu đồ với báo cáo tháng. */
    fun fromCashflow(report: CashflowReport): List<FlowPoint> = report.buckets.map { b ->
        val title = when (report.granularity) {
            ReportGranularity.MONTH -> "Tháng ${b.start.monthValue}/${b.start.year}"
            ReportGranularity.QUARTER -> "Quý ${(b.start.monthValue - 1) / 3 + 1}/${b.start.year}"
            ReportGranularity.YEAR -> "Năm ${b.start.year}"
        }
        FlowPoint(b.label, title, b.income, b.expense)
    }

    /** Các ngày [start, end) của một mốc. */
    private data class Span(val label: String, val title: String, val start: LocalDate, val end: LocalDate)

    private fun spans(month: YearMonth, scale: TimelineScale): List<Span> {
        val first = month.atDay(1)
        val next = month.plusMonths(1).atDay(1)
        return when (scale) {
            TimelineScale.DAY -> (1..month.lengthOfMonth()).map { day ->
                val date = month.atDay(day)
                Span("$day", "Ngày $day/${month.monthValue}", date, date.plusDays(1))
            }
            TimelineScale.WEEK -> generateSequence(first) { it.plusDays(WEEK_DAYS) }.takeWhile { it < next }.map { start ->
                val end = minOf(start.plusDays(WEEK_DAYS), next)
                val span = "${start.dayOfMonth}–${end.minusDays(1).dayOfMonth}"
                Span(span, "Ngày $span/${month.monthValue}", start, end)
            }.toList()
            TimelineScale.MONTH -> (MONTHS_BACK - 1 downTo 0).map { back ->
                val m = month.minusMonths(back.toLong())
                Span("T${m.monthValue}", "Tháng ${m.monthValue}/${m.year}", m.atDay(1), m.plusMonths(1).atDay(1))
            }
        }
    }
}
