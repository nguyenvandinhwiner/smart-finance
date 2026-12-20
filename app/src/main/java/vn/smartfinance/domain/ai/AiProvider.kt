package vn.smartfinance.domain.ai

import kotlinx.coroutines.flow.Flow
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.ai.advice.AdviceInput
import vn.smartfinance.domain.ai.advice.AdvicePlan

/**
 * Điểm mở rộng AI (ARCHITECTURE.md §5.2). Provider cloud chỉ nhận văn bản ĐÃ che bởi [AiOrchestrator];
 * [endpoint] = null với provider không cần key. Lỗi hạn mức trả `AppError.Network(429)`.
 */
interface AiProvider {
    val id: AiProviderId
    val requiresNetwork: Boolean

    suspend fun categorize(input: CategorizeInput, context: AiContext, endpoint: AiEndpoint?): AppResult<AiCategorization>

    suspend fun parseEntries(text: String, context: AiContext, endpoint: AiEndpoint?): AppResult<List<AiDraftEntry>>

    /**
     * Gợi ý danh mục cha–con và hạn mức ngân sách (D100) từ số liệu ĐÃ TÍNH SẴN trên máy.
     * Kết quả chỉ là đề xuất: `AdviceReview` kiểm tra lại trước khi hiện cho người dùng.
     */
    suspend fun advise(input: AdviceInput, endpoint: AiEndpoint?): AppResult<AdvicePlan> = UNSUPPORTED

    /** Request nhẹ (không tốn token nếu API cho phép) để kiểm tra key + model. */
    suspend fun ping(endpoint: AiEndpoint): AppResult<Unit>
}

private val UNSUPPORTED = AppResult.Failure(AppError.Validation("Bộ xử lý không hỗ trợ"))

/** Cấu hình AI theo hồ sơ; API key lưu mã hoá (Keystore), không nằm trong [AiSettings]. */
interface AiSettingsRepository {
    fun observe(profileId: Long): Flow<AiSettings>
    suspend fun setMode(profileId: Long, mode: AiMode): AppResult<Unit>
    /** Lưu Base URL + model (giá trị trống ⇒ mặc định). */
    suspend fun saveProvider(profileId: Long, provider: AiProviderId, settings: AiProviderSettings): AppResult<Unit>
    suspend fun saveApiKey(profileId: Long, provider: AiProviderId, apiKey: String): AppResult<Unit>
    suspend fun clearApiKey(profileId: Long, provider: AiProviderId): AppResult<Unit>
    suspend fun apiKey(profileId: Long, provider: AiProviderId): String?
}
