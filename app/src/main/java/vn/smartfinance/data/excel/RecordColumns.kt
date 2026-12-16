package vn.smartfinance.data.excel

import java.text.Normalizer
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** 11 cột chuẩn của `finance_assist_records.xlsx` — thứ tự export cố định (ARCHITECTURE.md §3). */
object RecordColumns {
    const val TIME = "Thời Gian"
    const val AMOUNT = "Số Tiền"
    const val CURRENCY = "Đơn Vị Tiền"
    const val WALLET = "Ví"
    const val CATEGORY = "Danh Mục"
    const val EXCLUDE = "Không Đưa Vào Báo Cáo"
    const val EVENT = "Sự Kiện"
    const val NOTE = "Ghi Chú"
    const val TRANSACTION = "__transaction__"
    const val TYPE = "__type__"
    const val PERSON = "__person__"

    val ORDER = listOf(TIME, AMOUNT, CURRENCY, WALLET, CATEGORY, EXCLUDE, EVENT, NOTE, TRANSACTION, TYPE, PERSON)
    val REQUIRED = listOf(TIME, AMOUNT, WALLET, CATEGORY)

    const val FILE_NAME = "finance_assist_records.xlsx"
    const val SHEET_NAME = "Sheet1"

    /** Giờ trong tệp là giờ Việt Nam, cố định để round-trip không phụ thuộc múi giờ máy. */
    val ZONE: ZoneId = ZoneId.of("Asia/Ho_Chi_Minh")
    val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

    /** So khớp header bỏ qua hoa/thường, khoảng trắng thừa và dạng Unicode tổ hợp. */
    fun normalize(header: String): String =
        Normalizer.normalize(header.trim(), Normalizer.Form.NFC).replace(Regex("\\s+"), " ").lowercase()
}

/** Một giao dịch theo đúng 11 cột, dùng chung cho import và export. */
data class RecordRow(
    val timestamp: Long,
    val amount: Long,
    val currency: String,
    val wallet: String,
    val category: String,
    val excludeFromReport: Boolean,
    val event: String?,
    val note: String?,
    val transactionCode: String?,
    val transactionType: String?,
    val person: String?,
)
