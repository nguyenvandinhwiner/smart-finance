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
)

/** Cài đặt thu thập tự động (không theo hồ sơ — gắn với thiết bị). */
data class CaptureSettings(
    val reminderHour: Int = DEFAULT_REMINDER_HOUR,
    val reminderMinute: Int = DEFAULT_REMINDER_MINUTE,
    val screenshotOcrEnabled: Boolean = false,
    /** URL HTTPS trả về tệp quy tắc ngân hàng JSON; null = không cập nhật từ xa. */
    val remoteRulesUrl: String? = null,
) {
    companion object {
        const val DEFAULT_REMINDER_HOUR = 21
        const val DEFAULT_REMINDER_MINUTE = 30
    }
}
