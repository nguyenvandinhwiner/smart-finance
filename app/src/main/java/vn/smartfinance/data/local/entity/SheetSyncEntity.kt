package vn.smartfinance.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Hàng đợi đẩy giao dịch bắt từ thông báo lên Google Sheets (Apps Script Webhook, D105).
 * Tách khỏi bảng `transactions` (sổ chính, đa hồ sơ, 11 cột Excel): hàng đợi chỉ là bản sao gửi đi.
 */
@Entity(
    tableName = "sheet_sync_queue",
    indices = [Index("profileId"), Index("syncStatus", "retryCount"), Index("timestamp")],
)
data class SheetSyncEntity(
    /** Chống ghi trùng tuyệt đối: SHA-256(packageName, title, text, postTime / 5000) — cùng thông báo ⇒ cùng id. */
    @PrimaryKey val id: String,
    val profileId: Long,
    /** Thời điểm giao dịch (epoch millis). */
    val timestamp: Long,
    /** `yyyy-MM-dd HH:mm:ss` theo múi giờ máy. */
    val formattedTime: String,
    /** MBB, VCB, TCB, BIDV… */
    val bankCode: String,
    /** [SheetSyncStatus.INCOME] hoặc [SheetSyncStatus.EXPENSE]. */
    val direction: String,
    /** Luôn dương, đơn vị đồng. */
    val amount: Long,
    /** Nội dung chuyển khoản đã tách bằng Regex (đã che STK/SĐT/thẻ). */
    val description: String,
    val category: String = "",
    /** Thông báo gốc đã che PII; xoá rỗng ngay khi đã đồng bộ (chỉ còn trên Sheet). */
    val rawText: String,
    val syncStatus: String = SheetSyncStatus.PENDING,
    val retryCount: Int = 0,
)

object SheetSyncStatus {
    const val PENDING = "PENDING"
    const val SYNCED = "SYNCED"
    const val FAILED = "FAILED"
    const val INCOME = "Thu"
    const val EXPENSE = "Chi"
}
