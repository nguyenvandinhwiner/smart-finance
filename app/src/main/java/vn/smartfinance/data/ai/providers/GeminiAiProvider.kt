package vn.smartfinance.data.ai.providers

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.core.common.flatMap
import vn.smartfinance.core.common.map
import vn.smartfinance.data.ai.AiHttp
import vn.smartfinance.domain.ai.AiCategorization
import vn.smartfinance.domain.ai.AiContext
import vn.smartfinance.domain.ai.AiDraftEntry
import vn.smartfinance.domain.ai.AiEndpoint
import vn.smartfinance.domain.ai.AiProvider
import vn.smartfinance.domain.ai.AiProviderId
import vn.smartfinance.domain.ai.AiTask
import vn.smartfinance.domain.ai.CategorizeInput
import vn.smartfinance.domain.ai.chat.ChatFacts
import vn.smartfinance.domain.ai.chat.ChatQuery
import javax.inject.Inject

/**
 * Google Gemini qua REST `generateContent` (gói miễn phí Google AI Studio, BYOK).
 * Model Routing: phân loại/tách câu ⇒ `fastModel` (flash-lite), phân tích ⇒ `smartModel` (flash).
 * Đầu ra ép JSON bằng `responseMimeType = application/json` + `responseSchema`.
 */
class GeminiAiProvider @Inject constructor(private val http: AiHttp) : AiProvider {
    override val id = AiProviderId.GEMINI
    override val requiresNetwork = true

    override suspend fun categorize(input: CategorizeInput, context: AiContext, endpoint: AiEndpoint?): AppResult<AiCategorization> =
        generate(endpoint, AiTask.CLASSIFY, CloudPrompts.CATEGORIZE_SYSTEM, CloudPrompts.categorizeUser(input, context), CloudPrompts.CATEGORIZE_SCHEMA)
            .flatMap { CloudPrompts.readCategorization(it, context) }

    override suspend fun parseEntries(text: String, context: AiContext, endpoint: AiEndpoint?): AppResult<List<AiDraftEntry>> =
        generate(endpoint, AiTask.PARSE_ENTRIES, CloudPrompts.PARSE_SYSTEM, CloudPrompts.parseUser(text, context), CloudPrompts.PARSE_SCHEMA)
            .flatMap { CloudPrompts.readEntries(it, context) }

    override suspend fun planQuestion(question: String, context: AiContext, endpoint: AiEndpoint?): AppResult<ChatQuery> =
        generate(endpoint, AiTask.CLASSIFY, ChatPrompts.PLAN_SYSTEM, ChatPrompts.planUser(question, context), ChatPrompts.PLAN_SCHEMA)
            .flatMap { ChatPrompts.readPlan(it, context) }

    /** Diễn giải bằng model phân tích (mặc định gemini-3.8-flash), trả văn bản thường. */
    override suspend fun explain(question: String, facts: ChatFacts, endpoint: AiEndpoint?): AppResult<String> =
        generate(endpoint, AiTask.ANALYZE, ChatPrompts.EXPLAIN_SYSTEM, ChatPrompts.explainUser(question, facts), schema = null)
            .map(ChatPrompts::cleanAnswer)

    /** Đọc thông tin model: xác nhận key + tên model mà không tốn lượt gọi sinh nội dung. */
    override suspend fun ping(endpoint: AiEndpoint): AppResult<Unit> =
        http.get("${base(endpoint)}/v1beta/models/${endpoint.settings.fastModel}", headers(endpoint)).map { }

    private suspend fun generate(
        endpoint: AiEndpoint?,
        task: AiTask,
        system: String,
        user: String,
        schema: JsonSchema?,
    ): AppResult<String> {
        val target = endpoint ?: return AppResult.Failure(AppError.AuthRequired)
        val url = "${base(target)}/v1beta/models/${target.settings.modelFor(task)}:generateContent"
        return http.post(url, headers(target), body(system, user, schema).toString()).flatMap(::extractText)
    }

    private fun body(system: String, user: String, schema: JsonSchema?): JsonObject = buildJsonObject {
        putJsonObject("systemInstruction") { putJsonArray("parts") { addJsonObject { put("text", system) } } }
        putJsonArray("contents") {
            addJsonObject {
                put("role", "user")
                putJsonArray("parts") { addJsonObject { put("text", user) } }
            }
        }
        putJsonObject("generationConfig") {
            if (schema != null) {
                put("responseMimeType", "application/json")
                put("responseSchema", schema.toGemini())
            }
            put("maxOutputTokens", MAX_OUTPUT_TOKENS)
        }
    }

    private fun headers(endpoint: AiEndpoint) = mapOf("x-goog-api-key" to endpoint.apiKey)

    private fun base(endpoint: AiEndpoint) = AiHttp.base(endpoint.settings.baseUrl, DEFAULT_BASE)

    companion object {
        private const val DEFAULT_BASE = "https://generativelanguage.googleapis.com"
        private const val MAX_OUTPUT_TOKENS = 4096

        /** Ghép các phần `text` của ứng viên đầu tiên; không có ⇒ lỗi (bị chặn an toàn, hết token…). */
        fun extractText(response: String): AppResult<String> = runCatching {
            val candidate = Json.parseToJsonElement(response).jsonObject["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
            candidate?.get("content")?.jsonObject?.get("parts")?.jsonArray
                ?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
                ?.joinToString("")
        }.getOrNull()?.takeIf(String::isNotBlank)?.let { AppResult.Success(it) }
            ?: AppResult.Failure(AppError.Validation("Gemini không trả nội dung"))
    }
}
