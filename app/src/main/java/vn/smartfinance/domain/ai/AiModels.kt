package vn.smartfinance.domain.ai

import vn.smartfinance.core.common.AppError

import vn.smartfinance.domain.model.CategoryKind

/** Bộ xử lý AI. Thêm nhà cung cấp mới = thêm hằng + một [AiProvider] (Hilt `@IntoSet`). */
enum class AiProviderId(val label: String, val requiresKey: Boolean) {
    LOCAL_HEURISTIC("Offline (trên máy)", false),
    GEMINI("Google Gemini", true),
    CLAUDE("Claude (Anthropic)", true),
}

/** Lựa chọn của người dùng; provider được chọn lỗi/hết lượt ⇒ thử provider cloud còn lại ⇒ Offline. */
enum class AiMode { AUTO, GEMINI, CLAUDE }

/** Loại tác vụ — quyết định model (Model Routing): tần suất cao dùng model nhẹ, phân tích dùng model mạnh. */
enum class AiTask { CLASSIFY, PARSE_ENTRIES, ANALYZE }

/** Cấu hình một provider cloud theo hồ sơ (không chứa API key). */
data class AiProviderSettings(
    /** null = endpoint chính thức; khác null = proxy/Custom Base URL (chỉ HTTPS). */
    val baseUrl: String? = null,
    /** Model cho tác vụ tần suất cao (phân loại, tách câu nhập nhanh). */
    val fastModel: String,
    /** Model cho tác vụ phân tích (Gợi ý danh mục & ngân sách, D100). */
    val smartModel: String,
    val hasKey: Boolean = false,
) {
    fun modelFor(task: AiTask): String = if (task == AiTask.ANALYZE) smartModel else fastModel

    /** Thứ tự model thử khi máy chủ quá tải: tác vụ phân tích lùi về model nhanh. */
    fun modelsFor(task: AiTask): List<String> = listOf(modelFor(task), fastModel).distinct()

    /** Các model khác nhau cần kiểm tra khi bấm "Kiểm tra kết nối". */
    fun models(): List<String> = listOf(fastModel, smartModel).distinct()
}

data class AiSettings(
    val mode: AiMode = AiMode.AUTO,
    val gemini: AiProviderSettings = DEFAULT_GEMINI,
    val claude: AiProviderSettings = DEFAULT_CLAUDE,
) {
    fun of(provider: AiProviderId): AiProviderSettings? = when (provider) {
        AiProviderId.GEMINI -> gemini
        AiProviderId.CLAUDE -> claude
        AiProviderId.LOCAL_HEURISTIC -> null
    }

    companion object {
        val DEFAULT_GEMINI = AiProviderSettings(fastModel = "gemini-3.5-flash-lite", smartModel = "gemini-3.8-flash")
        val DEFAULT_CLAUDE = AiProviderSettings(fastModel = "claude-haiku-4-5", smartModel = "claude-haiku-4-5")

        fun defaultsOf(provider: AiProviderId): AiProviderSettings? = AiSettings().of(provider)
    }
}

/** Thông tin gọi API: chỉ tồn tại trong bộ nhớ trong lúc gọi. */
class AiEndpoint(val apiKey: String, val settings: AiProviderSettings) {
    override fun toString(): String = "AiEndpoint(***)"
}

data class AiCategoryOption(val name: String, val kind: CategoryKind)

/** Ghi chú đã gán danh mục trong lịch sử — CHỈ dùng cho bộ xử lý Offline, không gửi lên cloud. */
data class LabeledNote(val note: String, val categoryName: String, val personName: String?)

data class AiContext(
    val categories: List<AiCategoryOption>,
    /** Tên người quen (`__person__`): giúp nhận diện và được che thành `[PERSON_n]` trước khi lên cloud. */
    val knownPeople: List<String> = emptyList(),
    val examples: List<LabeledNote> = emptyList(),
)

data class CategorizeInput(val text: String, val counterparty: String?, val income: Boolean)

data class AiCategorization(
    val categoryName: String?,
    val personName: String?,
    /** Ghi chú đã làm sạch (bỏ mã, ký hiệu ngân hàng); null = giữ nguyên. */
    val cleanNote: String?,
    /** Nội dung gốc quá chung chung để biết tiền dùng vào việc gì ⇒ `PENDING_NOTE`. */
    val tooGeneric: Boolean,
)

enum class WalletHint { CARD, CASH }

/** Một khoản tách ra từ câu nhập tự nhiên. [amount] luôn dương; chiều tiền do [kind] quyết định. */
data class AiDraftEntry(
    val amount: Long,
    val kind: CategoryKind,
    val categoryName: String?,
    val note: String?,
    val personName: String?,
    val wallet: WalletHint?,
)

/**
 * Kết quả kèm bộ xử lý đã thực sự trả lời (hiển thị cho người dùng).
 * [cloudError] = lỗi của AI cloud đã cấu hình khi phải lùi về Offline (để báo "Gemini lỗi: …").
 */
data class AiResult<T>(val value: T, val provider: AiProviderId, val cloudError: AppError? = null)
