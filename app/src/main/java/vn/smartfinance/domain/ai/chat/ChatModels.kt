package vn.smartfinance.domain.ai.chat

import vn.smartfinance.domain.ai.AiProviderId
import java.time.LocalDate
import java.time.YearMonth

/** Loại câu hỏi mà app trả lời được bằng phép tổng hợp trên dữ liệu thật. */
enum class ChatMetric { SPENDING, INCOME, SAVING_RATE, DEBT, NET_WORTH, TOP_SPENDING, UNKNOWN }

enum class ChatPeriodKind { TODAY, THIS_MONTH, LAST_MONTH, LAST_N_MONTHS, THIS_YEAR, LAST_YEAR, ALL_TIME }

/** [months] chỉ dùng với LAST_N_MONTHS: tháng hiện tại và (months − 1) tháng liền trước. */
data class ChatPeriod(val kind: ChatPeriodKind, val months: Int = 0) {

    /** Khoảng ngày [start, end) — end là ngày sau hôm nay với các kỳ còn đang chạy. */
    fun range(today: LocalDate): Pair<LocalDate, LocalDate> {
        val month = YearMonth.from(today)
        return when (kind) {
            ChatPeriodKind.TODAY -> today to today.plusDays(1)
            ChatPeriodKind.THIS_MONTH -> month.atDay(1) to today.plusDays(1)
            ChatPeriodKind.LAST_MONTH -> month.minusMonths(1).atDay(1) to month.atDay(1)
            ChatPeriodKind.LAST_N_MONTHS -> month.minusMonths(months.coerceIn(1, MAX_MONTHS) - 1L).atDay(1) to today.plusDays(1)
            ChatPeriodKind.THIS_YEAR -> LocalDate.of(today.year, 1, 1) to today.plusDays(1)
            ChatPeriodKind.LAST_YEAR -> LocalDate.of(today.year - 1, 1, 1) to LocalDate.of(today.year, 1, 1)
            ChatPeriodKind.ALL_TIME -> LocalDate.of(MIN_YEAR, 1, 1) to today.plusDays(1)
        }
    }

    fun label(today: LocalDate): String {
        val month = YearMonth.from(today)
        return when (kind) {
            ChatPeriodKind.TODAY -> "hôm nay"
            ChatPeriodKind.THIS_MONTH -> "tháng này (${month.monthValue}/${month.year})"
            ChatPeriodKind.LAST_MONTH -> month.minusMonths(1).let { "tháng trước (${it.monthValue}/${it.year})" }
            ChatPeriodKind.LAST_N_MONTHS -> {
                val n = months.coerceIn(1, MAX_MONTHS)
                val from = month.minusMonths(n - 1L)
                "$n tháng qua (${from.monthValue}/${from.year} – ${month.monthValue}/${month.year})"
            }
            ChatPeriodKind.THIS_YEAR -> "năm nay (${today.year})"
            ChatPeriodKind.LAST_YEAR -> "năm ngoái (${today.year - 1})"
            ChatPeriodKind.ALL_TIME -> "từ trước tới nay"
        }
    }

    companion object {
        const val MAX_MONTHS = 60
        private const val MIN_YEAR = 1970
    }
}

/** Câu hỏi đã được hiểu: chỉ là dữ liệu có kiểu — AI không bao giờ viết SQL hay chạm vào DB (D39). */
data class ChatQuery(
    val metric: ChatMetric,
    val period: ChatPeriod,
    val categoryName: String? = null,
    val personName: String? = null,
)

/**
 * Kết quả tính trên dữ liệu thật. [answer] là câu trả lời đầy đủ khi không có AI (offline);
 * [lines] là dữ kiện gửi cho AI diễn giải (đã qua PiiMasker ở AiOrchestrator).
 */
data class ChatFacts(val answer: String, val lines: List<String>, val found: Boolean = true)

data class ChatReply(val text: String, val provider: AiProviderId, val facts: List<String>)
