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
 * Anthropic Messages API (BYOK, mặc định `claude-haiku-4-5`) qua OkHttp.
 * Đầu ra ép JSON bằng structured outputs `output_config.format = json_schema`.
 */
class ClaudeAiProvider @Inject constructor(private val http: AiHttp) : AiProvider {
    override val id = AiProviderId.CLAUDE
    override val requiresNetwork = true

    override suspend fun categorize(input: CategorizeInput, context: AiContext, endpoint: AiEndpoint?): AppResult<AiCategorization> =
        message(endpoint, AiTask.CLASSIFY, CloudPrompts.CATEGORIZE_SYSTEM, CloudPrompts.categorizeUser(input, context), CloudPrompts.CATEGORIZE_SCHEMA)
            .flatMap { CloudPrompts.readCategorization(it, context) }

    override suspend fun parseEntries(text: String, context: AiContext, endpoint: AiEndpoint?): AppResult<List<AiDraftEntry>> =
        message(endpoint, AiTask.PARSE_ENTRIES, CloudPrompts.PARSE_SYSTEM, CloudPrompts.parseUser(text, context), CloudPrompts.PARSE_SCHEMA)
            .flatMap { CloudPrompts.readEntries(it, context) }

    override suspend fun planQuestion(question: String, context: AiContext, endpoint: AiEndpoint?): AppResult<ChatQuery> =
        message(endpoint, AiTask.CLASSIFY, ChatPrompts.PLAN_SYSTEM, ChatPrompts.planUser(question, context), ChatPrompts.PLAN_SCHEMA)
            .flatMap { ChatPrompts.readPlan(it, context) }

    /** Diễn giải bằng model phân tích (mặc định gemini-3.8-flash), trả văn bản thường. */
    override suspend fun explain(question: String, facts: ChatFacts, endpoint: AiEndpoint?): AppResult<String> =
        message(endpoint, AiTask.ANALYZE, ChatPrompts.EXPLAIN_SYSTEM, ChatPrompts.explainUser(question, facts), schema = null)
            .map(ChatPrompts::cleanAnswer)

    /** Models API: kiểm tra key + model, không tốn token. */
    override suspend fun ping(endpoint: AiEndpoint): AppResult<Unit> =
        http.get("${base(endpoint)}/v1/models/${endpoint.settings.fastModel}", headers(endpoint)).map { }

    private suspend fun message(
        endpoint: AiEndpoint?,
        task: AiTask,
        system: String,
        user: String,
        schema: JsonSchema?,
    ): AppResult<String> {
        val target = endpoint ?: return AppResult.Failure(AppError.AuthRequired)
        val body = body(target.settings.modelFor(task), system, user, schema).toString()
        return http.post("${base(target)}/v1/messages", headers(target), body).flatMap(::extractText)
    }

    private fun body(model: String, system: String, user: String, schema: JsonSchema?): JsonObject = buildJsonObject {
        put("model", model)
        put("max_tokens", MAX_TOKENS)
        put("system", system)
        putJsonArray("messages") {
            addJsonObject {
                put("role", "user")
                put("content", user)
            }
        }
        if (schema != null) {
            putJsonObject("output_config") {
                putJsonObject("format") {
                    put("type", "json_schema")
                    put("schema", schema.toClaude())
                }
            }
        }
    }

    private fun headers(endpoint: AiEndpoint) = mapOf("x-api-key" to endpoint.apiKey, "anthropic-version" to API_VERSION)

    private fun base(endpoint: AiEndpoint) = AiHttp.base(endpoint.settings.baseUrl, DEFAULT_BASE)

    companion object {
        private const val DEFAULT_BASE = "https://api.anthropic.com"
        private const val API_VERSION = "2026-10-21"
        private const val MAX_TOKENS = 4096

        /** Ghép các khối `text`; từ chối (`refusal`) hoặc bị cắt (`max_tokens`) ⇒ lỗi để fallback. */
        fun extractText(response: String): AppResult<String> = runCatching {
            val root = Json.parseToJsonElement(response).jsonObject
            val stop = root["stop_reason"]?.jsonPrimitive?.contentOrNull
            if (stop == "refusal" || stop == "max_tokens") return@runCatching null
            root["content"]?.jsonArray
                ?.filter { it.jsonObject["type"]?.jsonPrimitive?.contentOrNull == "text" }
                ?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
                ?.joinToString("")
        }.getOrNull()?.takeIf(String::isNotBlank)?.let { AppResult.Success(it) }
            ?: AppResult.Failure(AppError.Validation("Claude không trả nội dung"))
    }
}
