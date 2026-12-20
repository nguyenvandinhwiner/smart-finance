package vn.smartfinance.service

/** Việc cần làm với cảnh báo "Quét tự động ngừng đọc thông báo". */
enum class AccessAlertAction { SHOW, CLEAR, NONE }

/** Vì sao Quét tự động không đọc được thông báo. */
enum class AccessProblem {
    NONE,
    /** Quyền Truy cập thông báo bị tắt (D106). */
    NO_ACCESS,
    /** Vẫn "Đã cấp" nhưng hệ thống (pin/dọn RAM của Xiaomi/Oppo/Vivo…) đã tắt trình đọc và không tự bật lại (D110). */
    LISTENER_STOPPED,
}

/**
 * Quyết định cảnh báo (D106, D110): chỉ khi Quét tự động đang bật. Mỗi lần có sự cố cảnh báo một lần (người dùng vuốt
 * bỏ thì không làm phiền lại mỗi lượt kiểm tra); hết sự cố hoặc tắt Quét tự động ⇒ gỡ cảnh báo và chấm trên icon.
 */
object AccessAlertPolicy {
    fun problem(hasAccess: Boolean, listenerRunning: Boolean, scanEnabled: Boolean): AccessProblem = when {
        !scanEnabled -> AccessProblem.NONE
        !hasAccess -> AccessProblem.NO_ACCESS
        !listenerRunning -> AccessProblem.LISTENER_STOPPED
        else -> AccessProblem.NONE
    }

    fun decide(problem: AccessProblem, alerted: Boolean): AccessAlertAction = when {
        problem != AccessProblem.NONE -> if (alerted) AccessAlertAction.NONE else AccessAlertAction.SHOW
        alerted -> AccessAlertAction.CLEAR
        else -> AccessAlertAction.NONE
    }
}
