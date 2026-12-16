package vn.smartfinance.core.security

/**
 * Văn bản đã che dữ liệu nhạy cảm, kèm bảng token → giá trị gốc để khôi phục CỤC BỘ sau khi
 * nhận phản hồi từ Cloud AI (giá trị gốc không bao giờ rời thiết bị).
 */
class MaskedText(val text: String, private val tokens: Map<String, String>) {
    /** Thay các token `[PERSON_n]`… trong phản hồi bằng giá trị gốc. */
    fun restore(value: String?): String? {
        if (value == null) return null
        return tokens.entries.fold(value) { acc, (token, original) -> acc.replace(token, original) }
    }
}

/**
 * Điểm chặn duy nhất trước khi văn bản rời thiết bị (CLAUDE.md §1.2). Che bằng Regex, thứ tự quan trọng:
 * số dư → mã giao dịch → email → số thẻ → số điện thoại → số tài khoản/CCCD (dãy ≥ 6 chữ số) → tên người.
 * Số tiền giao dịch (vd "28k", "500.000") được GIỮ vì AI cần nó để tách khoản.
 */
object PiiMasker {

    fun mask(text: String, personNames: Collection<String> = emptyList()): MaskedText {
        val tokens = LinkedHashMap<String, String>()
        var out = text
        out = BALANCE.replace(out) { "${it.groupValues[1]} [BALANCE]" }
        out = TRANSACTION_REF.replace(out) { "${it.groupValues[1]} [REF]" }
        out = REF_CODE.replace(out, "[REF]")
        out = EMAIL.replace(out, "[EMAIL]")
        out = CARD.replace(out) { cardToken(it.value) }
        out = PHONE.replace(out, "[PHONE]")
        out = LONG_NUMBER.replace(out) { accountToken(it.value) }
        out = maskPeople(out, personNames, tokens)
        return MaskedText(out, tokens)
    }

    /** Tên người (từ `__person__`, người gửi/nhận): thay bằng `[PERSON_n]`, khôi phục được. */
    private fun maskPeople(text: String, names: Collection<String>, tokens: MutableMap<String, String>): String {
        var out = text
        names.map(String::trim).filter { it.length >= MIN_NAME_LENGTH }.distinct()
            .sortedByDescending(String::length)
            .forEach { name ->
                val pattern = Regex("(?<![\\p{L}\\d])${Regex.escape(name)}(?![\\p{L}\\d])", RegexOption.IGNORE_CASE)
                if (pattern.containsMatchIn(out)) {
                    val token = "[PERSON_${tokens.size + 1}]"
                    tokens[token] = name
                    out = pattern.replace(out, Regex.escapeReplacement(token))
                }
            }
        return out
    }

    /** Thẻ đã che sẵn của ngân hàng (4 số cuối) giữ nguyên 4 số cuối; còn lại che hết. */
    private fun cardToken(raw: String): String = "[CARD_${raw.filter(Char::isDigit).takeLast(4)}]"

    private fun accountToken(raw: String): String = "[ACC_${raw.filter(Char::isDigit).takeLast(2)}]"

    private const val MIN_NAME_LENGTH = 2

    /** Ranh giới từ theo chữ Unicode: `\b` của Java không coi "ư", "đ" là chữ. */
    private const val START = """(?<![\p{L}\d])"""
    private const val END = """(?![\p{L}\d])"""

    /** "SD: 12,345,678 VND", "Số dư 1.234.567đ", "So du TK: 5,000,000", "Balance 1,000". */
    private val BALANCE = Regex(
        START + """((?i:s[oố]\s*d[uư]|sd|balance|bal))""" + END +
            """\s*(?i:kh[aả]\s*d[uụ]ng|cu[oố]i|tk|t[aà]i\s*kho[aả]n)?\s*[:=]?\s*[+-]?\d[\d.,]*(?:\s?(?i:vn[dđ]|đ|d)""" + END + """)?""",
    )

    /** "Ma GD: FT2412345", "Ref: 1234ABC", "Số GD 99881", "Mã giao dịch 123". */
    private val TRANSACTION_REF = Regex(
        START + """((?i:m[aã]\s*gd|s[oố]\s*gd|m[aã]\s*giao\s*d[iị]ch|ref|trace|s[oố]\s*tham\s*chi[eế]u))""" + END +
            """\s*[:#]?\s*[A-Za-z0-9.\-/]*\d[A-Za-z0-9.\-/]*""",
    )

    /** Mã tham chiếu chữ + số liền nhau có ≥ 6 chữ số: "FT24123456789", "MBVCB.1234567.ABC". */
    private val REF_CODE = Regex(START + """(?=[A-Z0-9.]*[A-Z])(?=(?:[A-Z.]*\d){6})[A-Z0-9][A-Z0-9.]{7,}""" + END)

    private val EMAIL = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")

    /** 16–19 chữ số (có thể cách/gạch) hoặc dạng đã che "1234 56xx xxxx 7890", "****1234". */
    private val CARD = Regex(
        """(?i)(?<![\d*x])(?:\d{4}[ -]?[\dx*]{2,4}[ -]?[x*\d]{4}[ -]?\d{4}(?:[ -]?\d{1,3})?|[x*]{4,}[ -]?\d{4})(?!\d)""",
    )

    /** Số di động VN: 0xxxxxxxxx hoặc +84/84 xxxxxxxxx (có thể có dấu cách/chấm). */
    private val PHONE = Regex("""(?<!\d)(?:\+?84|0)(?:[\s.]?\d){9}(?!\d)""")

    /** Số tài khoản / CCCD / dãy số dài ≥ 6 chữ số liền nhau (không phải số tiền có dấu phân cách). */
    private val LONG_NUMBER = Regex(
        """(?<![\d.,])\d{6,}(?![\d.,])(?!\s?(?i:k|đ|d|vn[dđ]|tr|triệu|trieu|nghìn|nghin|ngàn)""" + END + ")",
    )
}
