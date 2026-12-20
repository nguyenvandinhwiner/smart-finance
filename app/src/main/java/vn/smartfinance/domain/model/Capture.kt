package vn.smartfinance.domain.model

/**
 * Giao dịch trích xuất tự động (thông báo ngân hàng, OCR biên lai) trước khi ghi vào sổ.
 * Không chứa nguyên văn thông báo; số tài khoản chỉ giữ tối đa 4 ký tự cuối.
 */
data class CapturedTransaction(
    val bankId: String?,
    val bankName: String?,
    /** Có dấu: dương = tiền vào, âm = tiền ra (đồng). */
    val amount: Long,
    val timestamp: Long,
    val accountHint: String? = null,
    val counterparty: String? = null,
    val message: String? = null,
    val source: TransactionSource,
    /** Nơi phát (tên gói app ngân hàng / app SMS); null = OCR. Không lưu DB. */
    val origin: String? = null,
    /** SHA-256 của nội dung thông báo (không chứa văn bản gốc) — cùng nội dung ⇒ cùng giao dịch. */
    val fingerprint: String? = null,
)

/** Cài đặt thu thập tự động (không theo hồ sơ — gắn với thiết bị). */
data class CaptureSettings(
    val reminderHour: Int = DEFAULT_REMINDER_HOUR,
    val reminderMinute: Int = DEFAULT_REMINDER_MINUTE,
    val screenshotOcrEnabled: Boolean = false,
    /** Giờ quét ảnh chụp màn hình mỗi ngày (một lần/ngày để tiết kiệm pin). */
    val screenshotScanHour: Int = DEFAULT_SCREENSHOT_HOUR,
    val screenshotScanMinute: Int = DEFAULT_SCREENSHOT_MINUTE,
    /** URL HTTPS trả về tệp quy tắc ngân hàng JSON; null = không cập nhật từ xa. */
    val remoteRulesUrl: String? = null,
) {
    companion object {
        const val DEFAULT_REMINDER_HOUR = 21
        const val DEFAULT_REMINDER_MINUTE = 30

        /** Trước giờ nhắc mặc định để giao dịch quét được kịp vào thông báo tổng hợp trong ngày. */
        const val DEFAULT_SCREENSHOT_HOUR = 21
        const val DEFAULT_SCREENSHOT_MINUTE = 0
    }
}
