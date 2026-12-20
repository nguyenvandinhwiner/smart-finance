package vn.smartfinance.domain.repository

import kotlinx.coroutines.flow.Flow
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.model.CaptureSettings

/** Cài đặt thu thập tự động (giờ nhắc, OCR ảnh chụp màn hình, URL quy tắc từ xa). */
interface CaptureSettingsRepository {
    fun observe(): Flow<CaptureSettings>
    suspend fun setReminderTime(hour: Int, minute: Int): AppResult<Unit>
    suspend fun setScreenshotOcrEnabled(enabled: Boolean): AppResult<Unit>
    suspend fun setScreenshotScanTime(hour: Int, minute: Int): AppResult<Unit>
    suspend fun setRemoteRulesUrl(url: String?): AppResult<Unit>
}

/** Bộ quy tắc đọc thông báo ngân hàng: có sẵn trong app + `assets/bank_rules.json` + tệp tải từ xa. */
interface BankRulesRepository {
    /** Tên các ngân hàng/ví đang hỗ trợ (theo thứ tự hiển thị). */
    fun supportedBanks(): List<String>
    /** Tải quy tắc từ [url] (chỉ HTTPS), kiểm tra hợp lệ, lưu đệm rồi nạp lại. Trả về số quy tắc tải được. */
    suspend fun refreshRemote(url: String): AppResult<Int>
}
