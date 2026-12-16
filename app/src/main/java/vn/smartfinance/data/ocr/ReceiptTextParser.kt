package vn.smartfinance.data.ocr

import vn.smartfinance.data.bank.BankText
import vn.smartfinance.domain.model.CapturedTransaction
import vn.smartfinance.domain.model.TransactionSource
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Đọc văn bản OCR của ảnh chụp biên lai chuyển khoản/thanh toán (Kotlin thuần, test được trên JVM).
 * Chỉ nhận ảnh có từ khoá biên lai ("thành công" + "chuyển khoản/chuyển tiền/giao dịch/thanh toán")
 * và có số tiền kèm đơn vị; mặc định là tiền RA trừ khi có dấu hiệu nhận tiền.
 * Không đoán ngân hàng từ ảnh (biên lai thường in tên ngân hàng NGƯỜI NHẬN) ⇒ ví mặc định "Tiền Thẻ".
 */
class ReceiptTextParser(private val zone: ZoneId = ZoneId.systemDefault()) {
    fun parse(ocrText: String, fallbackTime: Long): CapturedTransaction? {
        val original = ocrText.take(MAX_TEXT)
        val folded = BankText.fold(original)
        val lower = folded.lowercase()
        if (!isReceipt(lower)) return null
        val lines = original.lines().map(String::trim).filter(String::isNotEmpty)
        val amount = findAmount(folded) ?: return null
        val incoming = INCOMING.any(lower::contains)
        val partyLabels = if (incoming) SENDER_LABELS else RECEIVER_LABELS
        return CapturedTransaction(
            bankId = null,
            bankName = null,
            amount = if (incoming) amount else -amount,
            timestamp = findTime(lower, fallbackTime),
            counterparty = BankText.cleanName(valueAfter(lines, partyLabels) ?: inlineValue(original, folded, partyLabels)),
            message = BankText.cleanMessage(valueAfter(lines, MESSAGE_LABELS) ?: inlineValue(original, folded, MESSAGE_LABELS)),
            source = TransactionSource.OCR,
        )
    }

    fun isReceipt(lowerFolded: String): Boolean =
        SUCCESS.any(lowerFolded::contains) && ACTION.any(lowerFolded::contains)

    /**
     * Ưu tiên số ngay sau nhãn "Số tiền" (cùng dòng hoặc dòng sau); nếu không có, lấy số tiền có đơn vị đầu tiên.
     * Tìm trên toàn văn bản vì OCR hay ngắt dòng giữa số và đơn vị ("-75,000\nVND").
     */
    private fun findAmount(folded: String): Long? =
        LABELLED_AMOUNT.find(folded)?.let(::toAmount) ?: CURRENCY_AMOUNT.find(folded)?.let(::toAmount)

    private fun toAmount(match: MatchResult): Long? =
        match.groupValues[1].let(BankText::parseAmount)?.takeIf { it >= MIN_AMOUNT }

    private fun findTime(lowerFolded: String, fallback: Long): Long {
        DATE_THEN_TIME.find(lowerFolded)?.let { m -> toMillis("${m.groupValues[1]} ${m.groupValues[2]}")?.let { return it } }
        TIME_THEN_DATE.find(lowerFolded)?.let { m -> toMillis("${m.groupValues[2]} ${m.groupValues[1]}")?.let { return it } }
        return fallback
    }

    private fun toMillis(dateTime: String): Long? {
        val text = dateTime.replace('-', '/').let { if (it.count { c -> c == ':' } == 1) "$it:00" else it }
        return runCatching { LocalDateTime.parse(text, FORMAT).atZone(zone).toInstant().toEpochMilli() }.getOrNull()
    }

    /** Giá trị của nhãn: phần sau nhãn trên cùng dòng (bỏ ":"), hoặc dòng kế tiếp nếu dòng nhãn chỉ có nhãn. */
    private fun valueAfter(lines: List<String>, labels: List<String>): String? {
        lines.forEachIndexed { index, line ->
            val lower = BankText.fold(line).lowercase()
            val label = labels.firstOrNull { lower.startsWith(it) && (lower.length == it.length || !lower[it.length].isLetter()) }
                ?: return@forEachIndexed
            val rest = line.substring(label.length).trim().trimStart(':', '-').trim()
            return rest.ifEmpty { lines.getOrNull(index + 1) }
        }
        return null
    }

    /** Nhãn nằm giữa dòng ("… Người nhận: TRAN VAN D. Nội dung: …"): lấy tới dấu chấm hoặc hết dòng. */
    private fun inlineValue(original: String, folded: String, labels: List<String>): String? = labels.firstNotNullOfOrNull { label ->
        Regex("""\b${Regex.escape(label)}\s*:\s*([^.\n]+)""", RegexOption.IGNORE_CASE).find(folded)
            ?.groups?.get(1)?.range?.let(original::substring)
    }

    private companion object {
        const val MAX_TEXT = 4_000
        const val MIN_AMOUNT = 1_000L
        val SUCCESS = listOf("thanh cong", "successful", "hoan tat")
        val ACTION = listOf("chuyen khoan", "chuyen tien", "giao dich", "thanh toan", "transfer", "nhan tien")
        val INCOMING = listOf("nhan tien thanh cong", "ban da nhan", "nhan duoc", "tien vao")
        val RECEIVER_LABELS = listOf("ten nguoi nhan", "nguoi nhan", "tai khoan nhan", "chuyen den", "den", "toi", "nguoi thu huong")
        val SENDER_LABELS = listOf("ten nguoi chuyen", "nguoi chuyen", "nguoi gui", "tu")
        val MESSAGE_LABELS = listOf("noi dung chuyen khoan", "noi dung", "loi nhan", "dien giai", "ghi chu")
        const val NUMBER = """(\d{1,3}(?:[.,]\d{3})+|\d{4,})"""
        val LABELLED_AMOUNT = Regex("""\b(?:so tien(?: giao dich| chuyen)?|amount)\s*:?\s*[+\-−]?\s*$NUMBER""", RegexOption.IGNORE_CASE)
        val CURRENCY_AMOUNT = Regex("""[+\-−]?\s*$NUMBER\s*(?:vnd|d)\b""", RegexOption.IGNORE_CASE)
        val DATE_THEN_TIME = Regex("""(\d{2}[/-]\d{2}[/-]\d{4})[\s,\-]+(\d{2}:\d{2}(?::\d{2})?)""")
        val TIME_THEN_DATE = Regex("""(\d{2}:\d{2}(?::\d{2})?)[\s,\-]+(\d{2}[/-]\d{2}[/-]\d{4})""")
        val FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss")
    }
}
