package vn.smartfinance.data.sheets

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import vn.smartfinance.data.local.entity.SheetSyncEntity

/**
 * Hợp đồng JSON với `tools/google-apps-script/Code.gs`.
 * Gửi: `{ "token": "...", "transactions": [ {...}, ... ] }`. Nhận: `{ "status": "ok" | "duplicate" | "error" }`.
 * Apps Script luôn trả HTTP 200 nên phải đọc `status` trong thân phản hồi.
 */
object SheetWebhookProtocol {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Serializable
    private data class Row(
        val id: String,
        val timestamp: Long,
        val time: String,
        val bank: String,
        val direction: String,
        val amount: Long,
        val description: String,
        val category: String,
        val rawText: String,
    )

    @Serializable
    private data class Batch(val token: String, val transactions: List<Row>)

    @Serializable
    private data class Reply(val status: String = "")

    fun encode(token: String, rows: List<SheetSyncEntity>): String = json.encodeToString(
        Batch.serializer(),
        Batch(token, rows.map { Row(it.id, it.timestamp, it.formattedTime, it.bankCode, it.direction, it.amount, it.description, it.category, it.rawText) }),
    )

    /** "ok" (đã ghi) hoặc "duplicate" (Sheet đã có id) ⇒ coi như đã đồng bộ, không gửi lại. Trang HTML/lỗi ⇒ false. */
    fun isAccepted(body: String): Boolean = try {
        json.decodeFromString(Reply.serializer(), body).status in ACCEPTED
    } catch (e: SerializationException) {
        false
    } catch (e: IllegalArgumentException) {
        false
    }

    /** null = hợp lệ; ngược lại là lý do hiển thị cho người dùng. */
    fun validateUrl(url: String): String? = when {
        !url.startsWith("https://") -> "Webhook phải là địa chỉ https://"
        url.any(Char::isWhitespace) -> "Webhook không được chứa khoảng trắng"
        else -> null
    }

    private val ACCEPTED = setOf("ok", "duplicate")
}
