package vn.smartfinance.domain.finance

/**
 * Nhận diện lời nhắn chuyển khoản "chung chung" (không giúp biết tiền dùng vào việc gì):
 * trống, "chuyen tien", "Thanh toan QR", "NGUYEN VAN A chuyen tien", "CK"…
 * Giao dịch như vậy được lưu `PENDING_NOTE` để người dùng bổ sung ghi chú lúc 21:30.
 */
object GenericNoteDetector {
    private val GENERIC_PHRASES = listOf(
        "thanh toan qr", "chuyen tien", "chuyen khoan", "thanh toan", "nap tien", "rut tien",
        "giao dich", "nhan tien", "qr code", "qr", "ck", "tt", "gd", "payment", "transfer",
    )
    private val CONNECTORS = setOf("cho", "den", "toi", "tu", "qua", "vao", "tai", "ib", "mb", "app", "via", "fast", "napas")
    private val GENERIC = GENERIC_PHRASES.joinToString("|")

    /** "<tối đa 4 từ (thường là tên người)> chuyen tien" hoặc "chuyen tien cho <tên>". */
    private val NAME_THEN_GENERIC = Regex("""^(\w+ ){0,4}($GENERIC)( qr)?$""")
    private val GENERIC_THEN_NAME = Regex("""^($GENERIC)( qr)? (cho|den|toi|tu)( \w+){1,4}$""")

    fun isGeneric(message: String?, counterparty: String? = null): Boolean {
        var text = clean(message.orEmpty())
        clean(counterparty.orEmpty()).takeIf { it.isNotEmpty() }?.let { text = text.replace(it, " ").squash() }
        if (text.isEmpty()) return true
        if (NAME_THEN_GENERIC.matches(text) || GENERIC_THEN_NAME.matches(text)) return true
        val rest = text.split(' ').filterNot { it in CONNECTORS }.joinToString(" ").let(::stripGeneric)
        return rest.count(Char::isLetter) < MIN_MEANINGFUL_LETTERS
    }

    private fun stripGeneric(text: String): String =
        GENERIC_PHRASES.fold(" $text ") { acc, phrase -> acc.replace(" $phrase ", " ") }.squash()

    /** Bỏ dấu, chữ thường, bỏ số và ký tự đặc biệt. */
    private fun clean(text: String): String =
        TransactionFilters.normalize(text).replace(NON_LETTER, " ").squash()

    private fun String.squash(): String = trim().replace(SPACES, " ")

    private const val MIN_MEANINGFUL_LETTERS = 3
    private val NON_LETTER = Regex("[^a-z ]")
    private val SPACES = Regex("\\s+")
}
