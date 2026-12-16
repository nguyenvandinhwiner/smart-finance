package vn.smartfinance.domain.finance

import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.Transaction
import vn.smartfinance.domain.model.TransactionStatus
import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Khoảng thời gian dựng sẵn cho bộ lọc; [range] trả về [from, to) theo epoch millis. */
enum class PeriodPreset {
    THIS_MONTH, LAST_MONTH, LAST_3_MONTHS, THIS_YEAR, ALL;

    fun range(today: LocalDate, zone: ZoneId): LongRange {
        val month = today.withDayOfMonth(1)
        val (start, end) = when (this) {
            THIS_MONTH -> month to month.plusMonths(1)
            LAST_MONTH -> month.minusMonths(1) to month
            LAST_3_MONTHS -> month.minusMonths(2) to month.plusMonths(1)
            THIS_YEAR -> today.withDayOfYear(1) to today.withDayOfYear(1).plusYears(1)
            ALL -> return 0L until Long.MAX_VALUE
        }
        return start.atStartOfDay(zone).toInstant().toEpochMilli() until end.atStartOfDay(zone).toInstant().toEpochMilli()
    }
}

/** Các điều kiện lọc kết hợp với nhau bằng AND; null/rỗng = không lọc theo tiêu chí đó. */
data class TransactionFilter(
    val period: PeriodPreset = PeriodPreset.THIS_MONTH,
    val query: String = "",
    val walletId: Long? = null,
    /** Chọn danh mục cha ⇒ gồm cả các danh mục con của nó. */
    val categoryId: Long? = null,
    val event: String? = null,
    val pendingOnly: Boolean = false,
) {
    val activeCount: Int
        get() = listOf(walletId != null, categoryId != null, event != null, pendingOnly).count { it }
}

/** Ngày giao dịch kèm tổng thu/chi trong ngày, sắp mới nhất trước. */
data class DayGroup(val date: LocalDate, val items: List<Transaction>, val income: Long, val expense: Long)

object TransactionFilters {

    /** Lọc danh sách đã nằm trong khoảng thời gian (khoảng thời gian do truy vấn DB lo). */
    fun apply(transactions: List<Transaction>, categories: List<Category>, filter: TransactionFilter): List<Transaction> {
        val categoryIds = filter.categoryId?.let { selected -> expandCategory(selected, categories) }
        val categoryNames = categories.associate { it.id to normalize(it.name) }
        val query = normalize(filter.query)
        return transactions.filter { tx ->
            (filter.walletId == null || tx.walletId == filter.walletId) &&
                (categoryIds == null || tx.categoryId in categoryIds) &&
                (filter.event == null || tx.event?.trim().equals(filter.event, ignoreCase = true)) &&
                (!filter.pendingOnly || tx.status == TransactionStatus.PENDING_NOTE) &&
                (query.isEmpty() || matches(tx, query, categoryNames[tx.categoryId]))
        }
    }

    /** Danh mục được chọn + mọi danh mục con trực tiếp (cây chỉ có 2 cấp). */
    fun expandCategory(categoryId: Long, categories: List<Category>): Set<Long> =
        categories.filter { it.parentId == categoryId }.map { it.id }.toSet() + categoryId

    fun groupByDay(transactions: List<Transaction>, zone: ZoneId): List<DayGroup> =
        transactions
            .sortedByDescending { it.timestamp }
            .groupBy { Instant.ofEpochMilli(it.timestamp).atZone(zone).toLocalDate() }
            .map { (date, items) ->
                DayGroup(
                    date = date,
                    items = items,
                    income = items.filter { it.amount > 0 }.sumOf { it.amount },
                    expense = items.filter { it.amount < 0 }.sumOf { it.amount },
                )
            }

    /** Danh sách sự kiện khác nhau (giữ cách viết gặp đầu tiên), để gợi ý ở bộ lọc và màn nhập. */
    fun distinctEvents(transactions: List<Transaction>): List<String> =
        transactions.mapNotNull { it.event?.trim()?.takeIf(String::isNotEmpty) }
            .distinctBy { it.lowercase() }
            .sortedBy { normalize(it) }

    /** Bỏ dấu tiếng Việt + chữ thường để tìm "an uong" khớp "Ăn Uống". */
    fun normalize(text: String): String =
        Normalizer.normalize(text.trim().lowercase(), Normalizer.Form.NFD)
            .replace(DIACRITICS, "")
            .replace('đ', 'd')

    private fun matches(tx: Transaction, query: String, categoryName: String?): Boolean =
        listOfNotNull(tx.note, tx.personName, tx.event).any { normalize(it).contains(query) } ||
            categoryName?.contains(query) == true

    private val DIACRITICS = Regex("\\p{Mn}+")
}
