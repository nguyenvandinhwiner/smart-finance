package vn.smartfinance.core.common

import kotlin.math.abs

/** Định dạng và đọc số tiền VND (Long, đơn vị đồng) — không dùng Double cho phép tính tiền. */
object Money {

    /** 1234567 → "1.234.567 ₫"; [signed] = true thêm "+"/"−" theo dấu. */
    fun format(amount: Long, signed: Boolean = false): String {
        val digits = abs(amount).toString().reversed().chunked(3).joinToString(".").reversed()
        val sign = when {
            amount < 0 -> "−"
            signed && amount > 0 -> "+"
            else -> ""
        }
        return "$sign$digits ₫"
    }

    /** Phần trăm 1 chữ số thập phân, dấu phẩy kiểu Việt Nam (không phụ thuộc Locale máy): 57,5%. */
    fun percent(value: Double): String {
        val tenths = kotlin.math.round(value * 10).toLong()
        val sign = if (tenths < 0) "-" else ""
        val abs = kotlin.math.abs(tenths)
        return "$sign${abs / 10},${abs % 10}%"
    }

    /** Dạng gọn cho thẻ nhỏ: 1.250.000 → "1,25tr", 45.000 → "45k". */
    fun compact(amount: Long): String {
        val value = abs(amount)
        val sign = if (amount < 0) "−" else ""
        return when {
            value >= BILLION -> sign + trimDecimal(value, BILLION) + " tỷ"
            value >= MILLION -> sign + trimDecimal(value, MILLION) + "tr"
            value >= THOUSAND -> sign + trimDecimal(value, THOUSAND) + "k"
            else -> sign + value.toString()
        }
    }

    /**
     * Đọc số tiền người dùng gõ: "120000", "120.000", "120,000", "50k", "1,5tr", "1.5 triệu", "2 tỷ".
     * Trả về số đồng dương, hoặc null nếu không hợp lệ / vượt giới hạn.
     */
    fun parse(input: String): Long? {
        val text = input.trim().lowercase().replace(" ", "")
        if (text.isEmpty()) return null
        val unit = UNITS.entries.firstOrNull { text.endsWith(it.key) }
        val number = if (unit != null) text.dropLast(unit.key.length) else text
        val multiplier = unit?.value ?: 1L
        return if (multiplier == 1L) parseGrouped(number) else parseScaled(number, multiplier)
    }

    /** Như [parse] nhưng nhận cả 0 và số âm ("-500k", "−1,2tr") — dùng cho ô nhập số dư mới. */
    fun parseSigned(input: String): Long? {
        val text = input.trim()
        if (text.isEmpty()) return null
        val negative = text.startsWith("-") || text.startsWith("−")
        val body = if (negative) text.drop(1) else text
        if (body.trim().all { it == '0' } && body.isNotBlank()) return 0
        return parse(body)?.let { if (negative) -it else it }
    }

    /**
     * Gợi ý nhập nhanh khi người dùng mới gõ chữ số (chưa có đơn vị): "5" ⇒ 5.000 · 50.000 · 500.000 · 5.000.000;
     * "15" ⇒ 15.000 · 150.000 · 1.500.000 · 15.000.000. Gõ đã có k/tr/tỷ hoặc từ 5 chữ số trở lên ⇒ không gợi ý.
     */
    fun quickAmounts(input: String): List<Long> {
        val text = input.trim()
        if (text.isEmpty() || !text.all(Char::isDigit)) return emptyList()
        val base = text.trimStart('0').toLongOrNull()?.takeIf { it in 1 until QUICK_MAX_BASE } ?: return emptyList()
        return generateSequence(THOUSAND) { it * 10 }.take(QUICK_STEPS)
            .map { base * it }.filter { it in THOUSAND..MAX_AMOUNT && it > base }.toList()
    }

    /** Không có đơn vị: dấu "." và "," đều là phân cách hàng nghìn. */
    private fun parseGrouped(number: String): Long? {
        if (!number.matches(Regex("""\d{1,3}([.,]\d{3})*|\d+"""))) return null
        return number.filter(Char::isDigit).toLongOrNull()?.takeIf { it in 1..MAX_AMOUNT }
    }

    /** Có đơn vị (k/tr/tỷ): một dấu "." hoặc "," là phần thập phân, tối đa 3 chữ số lẻ. */
    private fun parseScaled(number: String, multiplier: Long): Long? {
        val match = Regex("""(\d+)(?:[.,](\d{1,3}))?""").matchEntire(number) ?: return null
        val whole = match.groupValues[1].toLongOrNull() ?: return null
        val fraction = match.groupValues[2]
        val fractionValue = if (fraction.isEmpty()) 0L else fraction.toLong() * multiplier / pow10(fraction.length)
        if (whole > MAX_AMOUNT / multiplier) return null
        return (whole * multiplier + fractionValue).takeIf { it in 1..MAX_AMOUNT }
    }

    private fun trimDecimal(value: Long, unit: Long): String {
        val hundredths = value * 100 / unit
        val whole = hundredths / 100
        val rest = (hundredths % 100).toString().padStart(2, '0').trimEnd('0')
        return if (rest.isEmpty()) whole.toString() else "$whole,$rest"
    }

    private fun pow10(n: Int): Long = (1..n).fold(1L) { acc, _ -> acc * 10 }

    private const val THOUSAND = 1_000L
    private const val MILLION = 1_000_000L
    private const val BILLION = 1_000_000_000L
    private const val QUICK_STEPS = 4
    private const val QUICK_MAX_BASE = 10_000L

    /** Trần 1 nghìn tỷ đồng/giao dịch — chặn lỗi gõ nhầm và tràn số. */
    const val MAX_AMOUNT = 1_000_000_000_000L

    /** Đơn vị dài đứng trước để "triệu" không bị khớp nhầm thành "u". */
    private val UNITS = linkedMapOf(
        "triệu" to MILLION, "trieu" to MILLION, "tr" to MILLION, "m" to MILLION,
        "tỷ" to BILLION, "ty" to BILLION, "b" to BILLION,
        "nghìn" to THOUSAND, "nghin" to THOUSAND, "ngàn" to THOUSAND, "k" to THOUSAND,
    )
}
