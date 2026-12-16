package vn.smartfinance.data.ai.providers

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.ai.AiContext
import vn.smartfinance.domain.ai.chat.ChatFacts
import vn.smartfinance.domain.ai.chat.ChatMetric
import vn.smartfinance.domain.ai.chat.ChatPeriod
import vn.smartfinance.domain.ai.chat.ChatPeriodKind
import vn.smartfinance.domain.ai.chat.ChatQuery
import vn.smartfinance.domain.finance.TransactionFilters
import vn.smartfinance.domain.model.CategoryKind

/** Prompt Hỏi đáp (Bước 7): AI chỉ (1) hiểu câu hỏi thành truy vấn có kiểu, (2) diễn giải số liệu app đã tính. */
internal object ChatPrompts {

    val PLAN_SYSTEM = "Bạn chuyển câu hỏi tài chính cá nhân tiếng Việt thành truy vấn có cấu trúc. " +
        "metric: spending (chi tiêu), income (thu nhập), saving_rate (tỷ lệ tiết kiệm), debt (ai nợ ai / cho mượn / vay), " +
        "net_worth (tổng tài sản), top_spending (chi nhiều nhất vào đâu), unknown (không thuộc các loại trên). " +
        "period: today, this_month, last_month, last_n_months (kèm months), this_year, last_year, all_time; " +
        "mặc định this_month, riêng debt và net_worth mặc định all_time. months: số tháng khi last_n_months, ngược lại 0. " +
        "category: tên y hệt một danh mục trong danh sách nếu câu hỏi nhắc tới, ngược lại rỗng. " +
        "person: tên người được hỏi (giữ nguyên token [PERSON_n] nếu có), ngược lại rỗng."

    val PLAN_SCHEMA = JsonSchema.Obj(
        listOf(
            "metric" to JsonSchema.Str(ChatMetric.entries.map { it.name.lowercase() }),
            "period" to JsonSchema.Str(ChatPeriodKind.entries.map { it.name.lowercase() }),
            "months" to JsonSchema.Integer,
            "category" to JsonSchema.Str(),
            "person" to JsonSchema.Str(),
        ),
    )

    val EXPLAIN_SYSTEM = "Bạn là trợ lý tài chính cá nhân nói tiếng Việt, thân thiện và rõ ràng. Trả lời câu hỏi CHỈ dựa trên " +
        "các dữ kiện đã được tính chính xác từ dữ liệu của người dùng: không bịa hay tự tính thêm số liệu, giữ nguyên cách viết số tiền. " +
        "Tối đa 4 câu, văn bản thường (không markdown, không bảng). Có thể thêm một nhận xét hoặc gợi ý ngắn nếu hữu ích. " +
        "Các token như [PERSON_1] là tên đã che: giữ nguyên token."

    fun planUser(question: String, context: AiContext): String = buildString {
        appendLine("Danh mục chi: ${names(context, CategoryKind.EXPENSE)}")
        appendLine("Danh mục thu: ${names(context, CategoryKind.INCOME)}")
        appendLine("Câu hỏi: ${question.take(MAX_QUESTION)}")
    }

    fun explainUser(question: String, facts: ChatFacts): String = buildString {
        appendLine("Câu hỏi: ${question.take(MAX_QUESTION)}")
        appendLine("Dữ kiện:")
        facts.lines.take(MAX_LINES).forEach { appendLine("- ${it.take(MAX_LINE)}") }
    }

    fun readPlan(json: String, context: AiContext): AppResult<ChatQuery> = try {
        val dto = JSON.decodeFromString<PlanDto>(json)
        val metric = ChatMetric.entries.firstOrNull { it.name.equals(dto.metric, ignoreCase = true) } ?: ChatMetric.UNKNOWN
        val kind = ChatPeriodKind.entries.firstOrNull { it.name.equals(dto.period, ignoreCase = true) } ?: ChatPeriodKind.THIS_MONTH
        val months = if (kind == ChatPeriodKind.LAST_N_MONTHS) dto.months.coerceIn(1, ChatPeriod.MAX_MONTHS) else 0
        AppResult.Success(ChatQuery(metric, ChatPeriod(kind, months), known(dto.category, context), dto.person.trim().take(MAX_LINE).ifEmpty { null }))
    } catch (e: IllegalArgumentException) {
        AppResult.Failure(AppError.Validation("Phản hồi AI không đúng định dạng"))
    }

    fun cleanAnswer(text: String): String = text.trim().replace("**", "").take(MAX_ANSWER)

    private fun names(context: AiContext, kind: CategoryKind) =
        context.categories.filter { it.kind == kind }.joinToString(", ") { it.name }

    private fun known(name: String, context: AiContext): String? {
        val key = TransactionFilters.normalize(name)
        if (key.isEmpty()) return null
        return context.categories.firstOrNull { TransactionFilters.normalize(it.name) == key }?.name
    }

    private const val MAX_QUESTION = 300
    private const val MAX_LINES = 20
    private const val MAX_LINE = 200
    private const val MAX_ANSWER = 1_500
    private val JSON = Json { ignoreUnknownKeys = true; isLenient = true }

    @Serializable
    private data class PlanDto(
        val metric: String = "unknown",
        val period: String = "this_month",
        val months: Int = 0,
        val category: String = "",
        val person: String = "",
    )
}
