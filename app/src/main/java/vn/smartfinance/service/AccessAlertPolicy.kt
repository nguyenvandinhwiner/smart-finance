package vn.smartfinance.service

/** Việc cần làm với cảnh báo "mất quyền đọc thông báo". */
enum class AccessAlertAction { SHOW, CLEAR, NONE }

/**
 * Quyết định cảnh báo mất quyền (D106): chỉ cảnh báo khi Quét tự động đang bật mà quyền bị tắt, mỗi lần mất quyền
 * cảnh báo một lần (người dùng vuốt bỏ thì không làm phiền lại mỗi lượt kiểm tra); có quyền lại hoặc tắt Quét tự động
 * ⇒ gỡ cảnh báo và chấm trên icon.
 */
object AccessAlertPolicy {
    fun decide(hasAccess: Boolean, scanEnabled: Boolean, alerted: Boolean): AccessAlertAction = when {
        !hasAccess && scanEnabled -> if (alerted) AccessAlertAction.NONE else AccessAlertAction.SHOW
        alerted -> AccessAlertAction.CLEAR
        else -> AccessAlertAction.NONE
    }
}
