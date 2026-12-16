package vn.smartfinance.data.ai.heuristic

import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.finance.TransactionFilters

/** Tiện ích văn bản cho bộ xử lý offline: so khớp không dấu theo từ, đọc số tiền tiếng Việt. */
internal object HeuristicText {

    /** Chữ thường, bỏ dấu, ký tự không phải chữ/số thành khoảng trắng, đệm 2 đầu để so khớp theo từ. */
    fun words(text: String): String =
        " " + TransactionFilters.normalize(text).replace(NON_WORD, " ").replace(SPACES, " ").trim() + " "

    fun containsPhrase(normalizedWords: String, phrase: String): Boolean = normalizedWords.contains(" $phrase ")

    fun tokens(text: String): Set<String> =
        words(text).trim().split(' ').filter { it.length >= 2 && it !in STOPWORDS && it.any(Char::isLetter) }.toSet()

    data class AmountMatch(val amount: Long, val range: IntRange)

    /**
     * Số tiền đầu tiên trong [text]: "28k", "500k", "1tr2", "1,5 triệu", "2 củ", "50.000đ", "120000".
     * Số không có đơn vị chỉ nhận khi ≥ 1.000 (tránh nhầm "2 ly", "3 người").
     */
    fun findAmount(text: String): AmountMatch? = AMOUNT.findAll(text).firstNotNullOfOrNull { match ->
        val number = match.groupValues[1]
        val unit = match.groupValues[2].lowercase()
        val tail = match.groupValues[3]
        val value = when {
            unit.isEmpty() || unit in CURRENCY_UNITS -> Money.parse(number)?.takeIf { it >= MIN_PLAIN_AMOUNT }
            tail.isNotEmpty() -> if (unit in MILLION_UNITS && number.all(Char::isDigit)) Money.parse("$number,${tail}tr") else null
            else -> Money.parse(number + (UNIT_ALIASES[unit] ?: unit))
        }
        value?.let { AmountMatch(it, match.range) }
    }

    private const val MIN_PLAIN_AMOUNT = 1_000L
    private val CURRENCY_UNITS = setOf("đ", "d", "vnd", "vnđ", "dong", "đồng")
    private val MILLION_UNITS = setOf("tr", "triệu", "trieu", "củ", "cu")
    private val UNIT_ALIASES = mapOf("củ" to "tr", "cu" to "tr", "ngan" to "k")
    private val AMOUNT = Regex(
        """(?<![\p{L}\d])(\d+(?:[.,]\d+)*)\s?(k|nghìn|nghin|ngàn|ngan|tr|triệu|trieu|củ|cu|tỷ|ty|vnđ|vnd|đồng|dong|đ|d)?(\d{1,3})?(?![\p{L}\d])""",
        RegexOption.IGNORE_CASE,
    )
    private val NON_WORD = Regex("[^a-z0-9]+")
    private val SPACES = Regex("\\s+")

    /** Từ không mang nghĩa phân loại (lời chuyển khoản chung chung, giới từ). */
    private val STOPWORDS = setOf(
        "chuyen", "tien", "khoan", "thanh", "toan", "cho", "tu", "den", "qua", "va", "cua", "nhan", "gd", "ck",
        "tt", "qr", "vnd", "mb", "ib", "the", "ngay", "luc", "voi", "mua", "di", "la", "nay", "do",
    )
}
