package vn.smartfinance.ui.components

import vn.smartfinance.core.common.AppError
import vn.smartfinance.domain.model.ImportReport

/** Thông điệp lỗi tiếng Việt cho người dùng — không bao giờ chứa dữ liệu tài chính. */
fun AppError.toMessage(): String = when (this) {
    AppError.Duplicate -> "Dữ liệu đã tồn tại"
    AppError.NotFound -> "Không tìm thấy dữ liệu"
    AppError.AuthRequired -> "Cần cấp lại quyền Google Drive — bấm \"Kết nối Google Drive\""
    is AppError.Validation -> reason
    is AppError.Network -> if (code != null) "Máy chủ báo lỗi (mã $code)" else "Không có kết nối mạng"
    is AppError.Storage -> cause.message?.takeIf { it.isNotBlank() } ?: "Lỗi đọc/ghi tệp"
    is AppError.Unknown -> "Đã xảy ra lỗi không mong muốn"
}

fun ImportReport.summary(): String = buildString {
    append("Đã nhập $inserted giao dịch")
    if (skippedDuplicates > 0) append(", bỏ qua $skippedDuplicates dòng trùng")
    if (repairedRows > 0) append(", tự sửa $repairedRows dòng lệch cột")
    append('.')
    if (createdAccounts.isNotEmpty()) append("\nVí mới: ${createdAccounts.joinToString()}")
    if (createdCategories.isNotEmpty()) append("\nDanh mục mới: ${createdCategories.joinToString()}")
    if (issues.isNotEmpty()) {
        append("\n${issues.size} dòng cần xem lại:")
        issues.take(MAX_ISSUES).forEach { append("\n• Dòng ${it.rowNumber}: ${it.reason}") }
        if (issues.size > MAX_ISSUES) append("\n…")
    }
}

private const val MAX_ISSUES = 10
