package vn.smartfinance.domain.finance

import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.Transaction
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/**
 * Giá trị danh mục đầu tư ở một mốc quá khứ, để lịch sử Tài Sản Ròng (= Ví + Tiết kiệm + Cho vay + Đầu tư − Nợ)
 * khớp với số hiện tại:
 * - mốc kết thúc ở hôm nay (hoặc sau) ⇒ giá trị theo giá hiện tại;
 * - cuối một tháng đã qua có số chốt ([PortfolioSummary.monthEndValues], D87) ⇒ dùng số chốt (khoá cứng);
 * - còn lại (tháng trước khi có tính năng chốt) ⇒ vốn của các khoản đã có từ ngày đó
 *   ([vn.smartfinance.domain.model.Investment.startAt]) + tiền bán thu về SAU mốc đó.
 * Tiền mua/bán ở ví là giao dịch thật nên vẫn đổi lớp Ví như mọi giao dịch khác.
 */
object InvestmentHistory {
    const val BUY_CATEGORY = "Mua Đầu Tư"
    const val SELL_CATEGORY = "Bán Đầu Tư"

    /** Danh mục "Bán Đầu Tư" (loại Điều chỉnh) — tiền bán tài sản về ví. */
    fun saleCategoryIds(categories: List<Category>): Set<Long> =
        categories.filter { it.kind == CategoryKind.ADJUSTMENT && it.name.equals(SELL_CATEGORY, ignoreCase = true) }.map { it.id }.toSet()

    /** (ngày, tiền thu về) của các lệnh bán lấy tiền đồng. */
    fun sales(transactions: List<Transaction>, categories: List<Category>, zone: ZoneId): List<Pair<LocalDate, Long>> {
        val ids = saleCategoryIds(categories)
        if (ids.isEmpty()) return emptyList()
        return transactions.filter { it.categoryId in ids && it.amount > 0 }.map { it.date(zone) to it.amount }
    }

    fun valueAt(
        end: LocalDate,
        today: LocalDate,
        holdings: List<Holding>,
        sales: List<Pair<LocalDate, Long>>,
        zone: ZoneId,
        monthEnd: Map<YearMonth, Long> = emptyMap(),
    ): Long {
        if (end >= today) return holdings.sumOf { it.value }
        if (end.dayOfMonth == end.lengthOfMonth()) monthEnd[YearMonth.from(end)]?.let { return it }
        val held = holdings.filter { Instant.ofEpochMilli(it.investment.startAt).atZone(zone).toLocalDate() <= end }
            .sumOf { it.investment.costBasis.coerceAtLeast(0) }
        return held + sales.filter { (date, _) -> date > end }.sumOf { it.second }
    }

}
