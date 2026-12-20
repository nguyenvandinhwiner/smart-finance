package vn.smartfinance.service

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.usecase.CaptureOutcome
import javax.inject.Inject
import javax.inject.Singleton

/** Kết quả xử lý một thông báo — chỉ để người dùng tự kiểm tra, không chứa nội dung/số tiền. */
enum class CaptureEventKind(val label: String) {
    SAVED("Đã ghi giao dịch"),
    PENDING_NOTE("Đã ghi, chờ bổ sung ghi chú"),
    DUPLICATE("Trùng giao dịch đã có, bỏ qua"),
    DISABLED("Bỏ qua: Quét tự động đang tắt"),
    NO_PROFILE("Bỏ qua: chưa có hồ sơ"),
    NOT_RECOGNIZED("Chưa nhận dạng được (quảng cáo, OTP hoặc mẫu mới)"),
    FAILED("Lỗi khi ghi giao dịch"),
}

data class CaptureEvent(val at: Long, val packageName: String, val kind: CaptureEventKind)

data class CaptureDiagnosticsState(val listenerConnected: Boolean = false, val events: List<CaptureEvent> = emptyList())

/**
 * Chẩn đoán Quét tự động trong bộ nhớ (mất khi tắt app): trình đọc thông báo có đang chạy không, và kết quả các
 * thông báo ngân hàng/ví gần nhất. Chỉ giữ tên gói app + loại kết quả (CLAUDE.md §1.2: không giữ nội dung thông báo).
 */
@Singleton
class CaptureDiagnostics @Inject constructor() {
    private val _state = MutableStateFlow(CaptureDiagnosticsState())
    val state: StateFlow<CaptureDiagnosticsState> = _state.asStateFlow()

    fun setConnected(connected: Boolean) = _state.update { it.copy(listenerConnected = connected) }

    fun record(packageName: String, kind: CaptureEventKind, at: Long) =
        _state.update { it.copy(events = (listOf(CaptureEvent(at, packageName, kind)) + it.events).take(MAX_EVENTS)) }

    companion object {
        const val MAX_EVENTS = 10

        fun kindOf(result: AppResult<CaptureOutcome>): CaptureEventKind = when (result) {
            is AppResult.Failure -> CaptureEventKind.FAILED
            is AppResult.Success -> when (val o = result.data) {
                is CaptureOutcome.Saved -> if (o.pendingNote) CaptureEventKind.PENDING_NOTE else CaptureEventKind.SAVED
                CaptureOutcome.Duplicate -> CaptureEventKind.DUPLICATE
                CaptureOutcome.Disabled -> CaptureEventKind.DISABLED
                CaptureOutcome.NoProfile -> CaptureEventKind.NO_PROFILE
            }
        }
    }
}
