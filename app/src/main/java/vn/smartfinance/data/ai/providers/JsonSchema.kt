package vn.smartfinance.data.ai.providers

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * Mô tả schema đầu ra một lần, xuất ra 2 dạng: `responseSchema` của Gemini (OpenAPI, kiểu viết HOA)
 * và JSON Schema của Claude (`output_config.format`, cần `additionalProperties: false`).
 * Mọi trường đều bắt buộc; "không có" được biểu diễn bằng chuỗi rỗng / "none".
 */
internal sealed interface JsonSchema {
    data class Obj(val fields: List<Pair<String, JsonSchema>>) : JsonSchema
    data class Arr(val items: JsonSchema) : JsonSchema
    data class Str(val values: List<String>? = null) : JsonSchema
    data object Integer : JsonSchema
    data object Bool : JsonSchema

    fun toGemini(): JsonObject = render(upper = true)

    fun toClaude(): JsonObject = render(upper = false)

    private fun render(upper: Boolean): JsonObject = buildJsonObject {
        fun type(name: String) = put("type", if (upper) name.uppercase() else name)
        when (val s = this@JsonSchema) {
            is Obj -> {
                type("object")
                putJsonObject("properties") { s.fields.forEach { (name, field) -> put(name, field.render(upper)) } }
                putJsonArray("required") { s.fields.forEach { add(it.first) } }
                if (upper) putJsonArray("propertyOrdering") { s.fields.forEach { add(it.first) } } else put("additionalProperties", false)
            }
            is Arr -> {
                type("array")
                put("items", s.items.render(upper))
            }
            is Str -> {
                type("string")
                s.values?.let { values -> putJsonArray("enum") { values.forEach { add(it) } } }
            }
            Integer -> type("integer")
            Bool -> type("boolean")
        }
    }
}

/** Phản hồi hết hạn mức token giữa chừng (JSON dở dang). */
internal const val CUT_OFF = "AI trả lời bị cắt giữa chừng (hết token), thử lại"
