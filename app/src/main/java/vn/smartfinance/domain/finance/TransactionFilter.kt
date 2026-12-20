package vn.smartfinance.domain.finance

import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.Transaction
import vn.smartfinance.domain.model.TransactionStatus
import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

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

/** Lọc theo chiều tiền: dấu của `amount` là nguồn sự thật cho thu/chi. */
enum class MoneyFlow { ALL, EXPENSE, INCOME }

/** Thứ tự danh sách giao dịch; sắp theo thời gian thì còn gom theo ngày, theo số tiền thì là danh sách phẳng. */
enum class TransactionSort {
    NEWEST, OLDEST, AMOUNT_DESC, AMOUNT_ASC;

    val byTime: Boolean get() = this == NEWEST || this == OLDEST
}

/** Các điều kiện lọc kết hợp với nhau bằng AND; null/rỗng = không lọc theo tiêu chí đó. [sort] không phải điều kiện lọc. */
data class TransactionFilter(
    val period: PeriodPreset = PeriodPreset.THIS_MONTH,
    val query: String = "",
    val walletId: Long? = null,
    /** Chọn danh mục cha ⇒ gồm cả các danh mục con của nó. */
    val categoryId: Long? = null,
    val event: String? = null,
    val pendingOnly: Boolean = false,
    val flow: MoneyFlow = MoneyFlow.ALL,
    val sort: TransactionSort = TransactionSort.NEWEST,
) {
    val activeCount: Int
        get() = listOf(walletId != null, categoryId != null, event != null, pendingOnly, flow != MoneyFlow.ALL).count { it }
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
                matchesFlow(tx.amount, filter.flow) &&
                (query.isEmpty() || matches(tx, query, categoryNames[tx.categoryId]))
        }
    }

    /** Danh mục được chọn + mọi danh mục con trực tiếp (cây chỉ có 2 cấp). */
    fun expandCategory(categoryId: Long, categories: List<Category>): Set<Long> =
        categories.filter { it.parentId == categoryId }.map { it.id }.toSet() + categoryId

    /** Gom theo ngày; [newestFirst] = false ⇒ ngày cũ trước và giao dịch trong ngày cũng cũ trước. */
    fun groupByDay(transactions: List<Transaction>, zone: ZoneId, newestFirst: Boolean = true): List<DayGroup> =
        transactions
            .let { list -> if (newestFirst) list.sortedByDescending { it.timestamp } else list.sortedBy { it.timestamp } }
            .groupBy { Instant.ofEpochMilli(it.timestamp).atZone(zone).toLocalDate() }
            .map { (date, items) ->
                DayGroup(
                    date = date,
                    items = items,
                    income = items.filter { it.amount > 0 }.sumOf { it.amount },
                    expense = items.filter { it.amount < 0 }.sumOf { it.amount },
                )
            }

    /** Sắp theo độ lớn số tiền (thu và chi cùng xét trị tuyệt đối); bằng nhau thì giao dịch mới hơn trước. */
    fun sortByAmount(transactions: List<Transaction>, largestFirst: Boolean): List<Transaction> {
        val bySize = if (largestFirst) compareByDescending<Transaction> { abs(it.amount) } else compareBy { abs(it.amount) }
        return transactions.sortedWith(bySize.thenByDescending { it.timestamp })
    }

    private fun matchesFlow(amount: Long, flow: MoneyFlow): Boolean = when (flow) {
        MoneyFlow.ALL -> true
        MoneyFlow.EXPENSE -> amount < 0
        MoneyFlow.INCOME -> amount > 0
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
