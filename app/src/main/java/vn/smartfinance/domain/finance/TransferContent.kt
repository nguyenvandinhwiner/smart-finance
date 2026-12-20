package vn.smartfinance.domain.finance

/**
 * So nội dung chuyển khoản + người nhận/gửi của hai giao dịch tự động (D108). Thông báo app, SMS và ảnh biên lai của
 * CÙNG một khoản viết khác định dạng (mã giao dịch, "ND:", "CT tu…") nhưng giữ nguyên lời nhắn và tên ⇒ so theo từ:
 * bỏ dấu, bỏ từ có chữ số (mã GD, số TK, giờ, số tiền) và từ ngân hàng chung chung, rồi xem bên ít từ hơn có nằm
 * gần trọn trong bên kia không. Một bên không còn từ nào (vd chỉ "Thanh toan QR") ⇒ không kết luận được ⇒ không khác.
 */
object TransferContent {
    private const val SAME_RATIO = 0.8
    private val SPLIT = Regex("[^a-z0-9]+")
    private val STOP_WORDS = setOf(
        "nd", "noi", "dung", "gd", "giao", "dich", "ct", "ck", "chuyen", "khoan", "tien", "thanh", "toan", "qr", "code",
        "tu", "toi", "den", "cho", "qua", "vao", "tai", "nhan", "gui", "nguoi", "tk", "so", "du", "sd", "vnd",
        "ref", "ma", "luc", "ngay", "mb", "ib", "app", "via", "fast", "napas", "ft", "payment", "transfer", "dien", "giai",
    )

    /** Từ có nghĩa của văn bản (đã bỏ dấu, chữ thường). */
    fun tokens(text: String?): Set<String> =
        TransactionFilters.normalize(text.orEmpty()).split(SPLIT)
            .filter { it.isNotEmpty() && it.none(Char::isDigit) && it !in STOP_WORDS }
            .toSet()

    /** true khi CẢ HAI bên có nội dung và nội dung khác nhau rõ ràng (khác lời nhắn hoặc khác người). */
    fun differs(a: String?, b: String?): Boolean {
        val left = tokens(a)
        val right = tokens(b)
        if (left.isEmpty() || right.isEmpty()) return false
        val shared = left.count(right::contains)
        return shared.toDouble() / minOf(left.size, right.size) < SAME_RATIO
    }
}
