package vn.smartfinance.ui.components

import vn.smartfinance.core.common.AppError
import vn.smartfinance.domain.model.ImportReport
import java.io.InterruptedIOException
import javax.net.ssl.SSLException

/** Thông điệp lỗi tiếng Việt cho người dùng — không bao giờ chứa dữ liệu tài chính. */
fun AppError.toMessage(): String = when (this) {
    AppError.Duplicate -> "Dữ liệu đã tồn tại"
    AppError.NotFound -> "Không tìm thấy dữ liệu"
    AppError.AuthRequired -> "Cần cấp lại quyền Google Drive — bấm \"Kết nối Google Drive\""
    is AppError.Validation -> reason
    is AppError.Network -> when {
        code != null -> "Máy chủ báo lỗi (mã $code)"
        cause is SSLException -> SSL_BLOCKED
        cause is InterruptedIOException -> TIMEOUT
        else -> "Không có kết nối mạng"
    }
    is AppError.Storage -> cause.message?.takeIf { it.isNotBlank() } ?: "Lỗi đọc/ghi tệp"
    is AppError.Unknown -> "Đã xảy ra lỗi không mong muốn"
}

/** Lỗi khi gọi Gemini/Claude, nói rõ việc người dùng cần làm. */
fun AppError.toAiMessage(): String = when {
    this is AppError.Network && (code == 401 || code == 403) -> "API Key không hợp lệ hoặc chưa được cấp quyền"
    this is AppError.Network && code == 400 -> "API Key hoặc tên model không hợp lệ (mã 400) — kiểm tra ở Tuỳ chỉnh › AI"
    this is AppError.Network && code == 404 -> "Không tìm thấy model — kiểm tra tên model trong mục Nâng cao của Tuỳ chỉnh › AI"
    this is AppError.Network && code == 429 -> "Đã hết hạn mức gọi (429) — thử lại sau, app sẽ tạm dùng Offline"
    this is AppError.Network && code != null && code >= 500 -> "Máy chủ AI đang quá tải (mã $code), đã tự thử lại và đổi model nhanh vẫn lỗi — đợi vài phút rồi bấm Tạo lại"
    this is AppError.Network && code != null -> "Máy chủ AI báo lỗi (mã $code)"
    this is AppError.Network && cause is SSLException -> SSL_BLOCKED
    this is AppError.Network && cause is InterruptedIOException -> TIMEOUT
    this is AppError.Network -> "Không kết nối được — kiểm tra mạng hoặc Base URL"
    this is AppError.Validation -> reason
    else -> "Gọi AI thất bại"
}

fun ImportReport.summary(): String = buildString {
    append("Đã nhập $inserted giao dịch")
    if (skippedDuplicates > 0) append(", bỏ qua $skippedDuplicates dòng trùng")
    if (repairedRows > 0) append(", tự sửa $repairedRows dòng lệch cột")
    append('.')
    if (createdAccounts.isNotEmpty()) append("\nVí mới: ${createdAccounts.joinToString()}")
    if (createdCategories.isNotEmpty()) append("\nDanh mục mới: ${createdCategories.joinToString()}")
    if (restoredAccounts > 0) append("\nKhôi phục $restoredAccounts ví/sổ tiết kiệm (số dư đầu, lãi suất, kỳ hạn)")
    if (restoredInvestments > 0) append("\nKhôi phục $restoredInvestments khoản đầu tư")
    if (restoredCategories > 0) append("\nKhôi phục $restoredCategories danh mục (cả danh mục con)")
    if (restoredBudgets > 0) append("\nKhôi phục $restoredBudgets ngân sách")
    if (issues.isNotEmpty()) {
        append("\n${issues.size} dòng cần xem lại:")
        issues.take(MAX_ISSUES).forEach { append("\n• Dòng ${it.rowNumber}: ${it.reason}") }
        if (issues.size > MAX_ISSUES) append("\n…")
    }
}

private const val MAX_ISSUES = 10

/** HTTPS bị chặn: thường do phần mềm diệt virus quét HTTPS (Avast/Kaspersky…), proxy, Wi-Fi công cộng hoặc giờ máy sai. */
const val TIMEOUT = "Máy chủ AI phản hồi quá lâu — thử lại, hoặc chọn model nhanh hơn ở mục Nâng cao"

const val SSL_BLOCKED = "Kết nối bảo mật bị chặn (SSL) — phần mềm diệt virus quét HTTPS, proxy/Wi-Fi công cộng hoặc giờ máy sai. " +
    "Dùng máy ảo: tắt \"quét HTTPS\" của phần mềm diệt virus trên máy tính."
