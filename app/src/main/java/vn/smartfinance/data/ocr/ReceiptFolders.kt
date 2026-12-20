package vn.smartfinance.data.ocr

import vn.smartfinance.data.bank.BankText

/**
 * Thư mục ảnh có thể chứa biên lai (D107): ảnh chụp màn hình, và ảnh app ngân hàng/ví tự lưu khi bấm "Lưu ảnh/Chia sẻ"
 * (thư mục mang tên ngân hàng). Ảnh camera, Zalo, Facebook… bị bỏ để không OCR cả thư viện ảnh (tốn pin).
 */
object ReceiptFolders {
    private val SCREENSHOT = listOf("screenshot", "screen shot", "screencapture", "anh chup man hinh")
    private val BANK_WORDS = listOf(
        "bank", "vietcombank", "vcb", "techcombank", "tcb", "bidv", "vietinbank", "agribank", "acb", "vpbank", "tpbank",
        "mbbank", "mb bank", "sacombank", "hdbank", "shb", "vib", "msb", "ocb", "seabank", "eximbank", "lpbank", "abbank",
        "namabank", "bvbank", "pvcombank", "kienlongbank", "baoviet", "cake", "timo", "momo", "zalopay", "viettel money",
        "viettelmoney", "vnpay", "shopeepay", "payoo", "smartbanking", "biên lai", "bien lai", "receipt", "hoa don",
    )
    private val BANK_PATTERN = Regex(BANK_WORDS.joinToString("|") { """(?<![a-z])${Regex.escape(BankText.fold(it))}(?![a-z])""" })

    /** [bucket]: BUCKET_DISPLAY_NAME; [relativePath]: RELATIVE_PATH (Android 10+), vd "Pictures/MB Bank/". */
    fun isCandidate(bucket: String?, relativePath: String?): Boolean {
        val text = BankText.fold("${bucket.orEmpty()} ${relativePath.orEmpty()}").lowercase()
        if (text.isBlank()) return false
        return SCREENSHOT.any(text::contains) || BANK_PATTERN.containsMatchIn(text) ||
            text.replace(" ", "").let { compact -> COMPACT_BANKS.any(compact::contains) }
    }

    /** Tên viết liền ("MBBank", "TPBank") dù thư mục có dấu cách ("MB Bank"). */
    private val COMPACT_BANKS = listOf("mbbank", "tpbank", "vpbank", "hdbank", "seabank", "zalopay", "viettelmoney")
}
