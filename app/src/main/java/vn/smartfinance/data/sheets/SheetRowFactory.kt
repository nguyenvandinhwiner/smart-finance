package vn.smartfinance.data.sheets

import vn.smartfinance.core.security.PiiMasker
import vn.smartfinance.data.local.entity.SheetSyncEntity
import vn.smartfinance.data.local.entity.SheetSyncStatus
import vn.smartfinance.domain.finance.DedupChecker
import vn.smartfinance.domain.model.CapturedTransaction
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs

/** Thông báo gốc sinh ra giao dịch — chỉ dùng để tạo id chống trùng và cột `Tin_nhan_goc`. */
data class NotificationOrigin(val packageName: String, val title: String, val text: String, val postTime: Long)

/** Dựng dòng hàng đợi Google Sheets từ giao dịch đã qua DedupChecker. Kotlin thuần ⇒ unit test được. */
object SheetRowFactory {

    private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

    /** Mã ngắn theo `bankId` của luật ngân hàng; ngân hàng chưa có mã ⇒ viết hoa `bankId`. */
    private val BANK_CODES = mapOf(
        "mbbank" to "MBB", "vietcombank" to "VCB", "techcombank" to "TCB", "bidv" to "BIDV", "vib" to "VIB",
        "acb" to "ACB", "momo" to "MOMO", "zalopay" to "ZALOPAY", "generic" to "KHAC",
    )

    /** Bucket 5 giây: hệ thống/app đăng lại cùng thông báo trong vài giây ⇒ vẫn ra cùng id. */
    private const val POST_TIME_BUCKET_MILLIS = 5_000L

    fun dedupId(origin: NotificationOrigin): String = with(origin) {
        DedupChecker.sha256("$packageName\u0000$title\u0000$text\u0000${postTime / POST_TIME_BUCKET_MILLIS}")
    }

    fun bankCode(bankId: String?): String = bankId?.lowercase()?.let { BANK_CODES[it] ?: it.uppercase() } ?: "KHAC"

    fun create(profileId: Long, captured: CapturedTransaction, origin: NotificationOrigin, zone: ZoneId): SheetSyncEntity =
        SheetSyncEntity(
            id = dedupId(origin),
            profileId = profileId,
            timestamp = captured.timestamp,
            formattedTime = TIME_FORMAT.format(Instant.ofEpochMilli(captured.timestamp).atZone(zone)),
            bankCode = bankCode(captured.bankId),
            direction = if (captured.amount > 0) SheetSyncStatus.INCOME else SheetSyncStatus.EXPENSE,
            amount = abs(captured.amount),
            description = PiiMasker.mask(captured.message.orEmpty().trim()).text,
            rawText = PiiMasker.mask(listOf(origin.title, origin.text).filter(String::isNotBlank).joinToString(" | ")).text,
        )
}
