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
import vn.smartfinance.data.ai.OverloadRetry
import vn.smartfinance.domain.ai.AiCategorization
import vn.smartfinance.domain.ai.AiContext
import vn.smartfinance.domain.ai.AiDraftEntry
import vn.smartfinance.domain.ai.AiEndpoint
import vn.smartfinance.domain.ai.AiProvider
import vn.smartfinance.domain.ai.AiProviderId
import vn.smartfinance.domain.ai.AiTask
import vn.smartfinance.domain.ai.CategorizeInput
import vn.smartfinance.domain.ai.advice.AdviceInput
import vn.smartfinance.domain.ai.advice.AdvicePlan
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

    /** Gợi ý danh mục & ngân sách (D100) bằng model phân tích, đầu ra JSON theo schema. */
    override suspend fun advise(input: AdviceInput, endpoint: AiEndpoint?): AppResult<AdvicePlan> =
        generate(endpoint, AiTask.ANALYZE, AdvicePrompts.SYSTEM, AdvicePrompts.user(input), AdvicePrompts.SCHEMA)
            .flatMap(AdvicePrompts::read)

    /** Đọc thông tin CẢ HAI model (nhanh + phân tích): xác nhận key + tên model mà không tốn lượt sinh nội dung. */
    override suspend fun ping(endpoint: AiEndpoint): AppResult<Unit> =
        endpoint.settings.models().fold(AppResult.Success(Unit) as AppResult<Unit>) { acc, model ->
            acc.flatMap { http.get("${base(endpoint)}/v1beta/models/$model", headers(endpoint)).map { } }
        }

    private suspend fun generate(
        endpoint: AiEndpoint?,
        task: AiTask,
        system: String,
        user: String,
        schema: JsonSchema?,
    ): AppResult<String> {
        val target = endpoint ?: return AppResult.Failure(AppError.AuthRequired)
        val slow = task == AiTask.ANALYZE
        val body = body(system, user, schema, slow).toString()
        return OverloadRetry.run(target.settings.modelsFor(task)) { model ->
            http.post("${base(target)}/v1beta/models/$model:generateContent", headers(target), body, slow)
        }.flatMap(::extractText)
    }

    private fun body(system: String, user: String, schema: JsonSchema?, long: Boolean): JsonObject = buildJsonObject {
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
            // Model phân tích có suy luận: token suy nghĩ tính chung vào hạn mức này, quá thấp ⇒ JSON bị cắt.
            put("maxOutputTokens", if (long) MAX_ANALYZE_TOKENS else MAX_OUTPUT_TOKENS)
        }
    }

    private fun headers(endpoint: AiEndpoint) = mapOf("x-goog-api-key" to endpoint.apiKey)

    private fun base(endpoint: AiEndpoint) = AiHttp.base(endpoint.settings.baseUrl, DEFAULT_BASE)

    companion object {
        private const val DEFAULT_BASE = "https://generativelanguage.googleapis.com"
        private const val MAX_OUTPUT_TOKENS = 4096
        private const val MAX_ANALYZE_TOKENS = 16384

        /** Ghép các phần `text` của ứng viên đầu tiên; không có ⇒ lỗi (bị chặn an toàn, hết token…). */
        fun extractText(response: String): AppResult<String> {
            if (finishReason(response) == "MAX_TOKENS") return AppResult.Failure(AppError.Validation(CUT_OFF))
            return text(response)
        }

        private fun finishReason(response: String): String? = runCatching {
            Json.parseToJsonElement(response).jsonObject["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("finishReason")?.jsonPrimitive?.contentOrNull
        }.getOrNull()

        private fun text(response: String): AppResult<String> = runCatching {
            val candidate = Json.parseToJsonElement(response).jsonObject["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
            candidate?.get("content")?.jsonObject?.get("parts")?.jsonArray
                ?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
                ?.joinToString("")
        }.getOrNull()?.takeIf(String::isNotBlank)?.let { AppResult.Success(it) }
            ?: AppResult.Failure(AppError.Validation("Gemini không trả nội dung"))
    }
}
