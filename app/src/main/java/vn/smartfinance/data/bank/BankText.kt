package vn.smartfinance.data.bank

import vn.smartfinance.core.common.Money
import java.text.Normalizer

/** Tiện ích văn bản dùng chung cho parser thông báo và OCR biên lai. */
object BankText {
    /** Bỏ dấu tiếng Việt nhưng GIỮ NGUYÊN độ dài chuỗi, để vị trí khớp regex dùng lại được trên chuỗi gốc. */
    fun fold(text: String): String {
        val out = StringBuilder(text.length)
        for (c in text) out.append(foldChar(c))
        return out.toString()
    }

    private fun foldChar(c: Char): Char = when {
        c.code < ASCII_LIMIT -> c
        c == 'đ' -> 'd'
        c == 'Đ' -> 'D'
        else -> Normalizer.normalize(c.toString(), Normalizer.Form.NFD).firstOrNull() ?: c
    }

    /**
     * Giờ phát sinh của thông báo: `Notification.when` (giờ gốc) nếu hợp lệ, ngược lại giờ đăng. Khởi động lại máy hoặc
     * app Tin nhắn cập nhật thông báo sẽ ĐĂNG LẠI thông báo cũ với giờ đăng mới — dùng giờ đăng thì giao dịch cũ lọt
     * qua chống trùng ±5 phút và bị ghi lần nữa.
     */
    fun eventTime(whenMillis: Long, postTime: Long): Long = if (whenMillis in 1..postTime) whenMillis else postTime

    /** "1,234,567" / "50.000" → số đồng dương; null nếu không hợp lệ. */
    fun parseAmount(raw: String): Long? = Money.parse(raw.trim())

    /**
     * Làm sạch lời nhắn chuyển khoản: bỏ mã tham chiếu ("MBVCB.123.456."), phần "CT tu <STK> …" của MB,
     * dãy số ≥ 6 chữ số (STK, mã giao dịch) — không lưu số tài khoản vào ghi chú.
     */
    fun cleanMessage(raw: String?): String? {
        var text = raw ?: return null
        text = CT_TAIL.replace(text, "")
        text = REF_CODE.replace(text, " ")
        text = LONG_DIGITS.replace(text, " ")
        text = text.replace(SPACES, " ").trim().trim('.', ',', '-', '|', ':', ';', ' ')
        return text.take(MAX_MESSAGE).takeIf(String::isNotEmpty)
    }

    /** Tên người/đơn vị: gọn khoảng trắng, bỏ dấu câu cuối, tối đa 60 ký tự. */
    fun cleanName(raw: String?): String? =
        raw?.replace(SPACES, " ")?.trim()?.trim('.', ',', ':', ';', '-')?.take(MAX_NAME)
            ?.takeIf { it.length >= 2 && it.any(Char::isLetter) }

    /** Chỉ giữ tối đa 4 ký tự cuối của số tài khoản (không lưu STK đầy đủ). */
    fun accountHint(raw: String?): String? = raw?.filter { it.isLetterOrDigit() || it == '*' }?.takeLast(4)?.takeIf(String::isNotEmpty)

    private const val ASCII_LIMIT = 128
    private const val MAX_MESSAGE = 200
    private const val MAX_NAME = 60
    private val CT_TAIL = Regex("""[.\s]*\bCT\s+(?:tu|từ|den|đến|toi|tới)\b.*$""", RegexOption.IGNORE_CASE)
    private val REF_CODE = Regex("""\b[A-Za-z]{0,10}\.?\d+(?:\.\d+)+\.?|\b[A-Za-z]{2,10}\.\d+\.?""")
    private val LONG_DIGITS = Regex("""\b[A-Za-z]{0,4}\d{6,}\b""")
    private val SPACES = Regex("\\s+")
}
