package vn.smartfinance.data.bank

import kotlinx.serialization.Serializable
import vn.smartfinance.domain.model.CapturedTransaction

/**
 * Plugin đọc thông báo biến động số dư của một ngân hàng/ví (ARCHITECTURE.md §5.1).
 * Thêm ngân hàng: thêm 1 [BankRule] (code hoặc `assets/bank_rules.json`/tệp từ xa) + bộ test mẫu.
 */
interface BankNotificationParser {
    val bankId: String
    val displayName: String
    /** Gói app ngân hàng phát thông báo. */
    val packageNames: Set<String>
    /** Tên người gửi SMS (tiêu đề thông báo của app Tin nhắn), vd "ACB", "Vietcombank". */
    val smsSenders: Set<String>
    fun canParse(title: String, text: String): Boolean
    /** null nếu không phải thông báo biến động số dư (quảng cáo, OTP…). */
    fun parse(title: String, text: String, postedAt: Long): CapturedTransaction?
}

/**
 * Quy tắc Regex khai báo cho một ngân hàng. Regex chạy trên văn bản đã BỎ DẤU (giữ nguyên độ dài),
 * không phân biệt hoa thường; giá trị trích ra lấy từ văn bản gốc nên vẫn giữ dấu tiếng Việt.
 * Nhóm có tên: `amount` (bắt buộc), `sign` (+/-), `time`, `acc`, `name`, `msg`.
 */
@Serializable
data class BankRule(
    val bankId: String,
    val displayName: String,
    val packageNames: List<String> = emptyList(),
    val smsSenders: List<String> = emptyList(),
    /** Ít nhất một từ khoá (không dấu) phải xuất hiện; rỗng = không yêu cầu. */
    val keywords: List<String> = emptyList(),
    val amountPattern: String,
    /** Dùng khi không có nhóm `sign`: từ khoá chiều tiền vào/ra (không dấu), xét tiền vào trước. */
    val incomingKeywords: List<String> = emptyList(),
    val outgoingKeywords: List<String> = emptyList(),
    val timePattern: String? = null,
    /** Mẫu `DateTimeFormatter`, thử lần lượt; không khớp ⇒ dùng giờ đăng thông báo. */
    val timeFormats: List<String> = emptyList(),
    val accountPattern: String? = null,
    val counterpartyPattern: String? = null,
    val messagePattern: String? = null,
)

@Serializable
data class BankRuleFile(val version: Int = 1, val rules: List<BankRule> = emptyList())
