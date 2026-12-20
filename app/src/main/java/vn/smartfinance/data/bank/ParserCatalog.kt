package vn.smartfinance.data.bank

import kotlinx.serialization.json.Json
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import java.time.format.DateTimeFormatter

/**
 * Danh sách parser đang hiệu lực; chọn parser theo gói app (hoặc người gửi SMS) rồi theo nội dung.
 * Không parser riêng nào khớp ⇒ thử [fallback] (mẫu chung, D96) với mọi app trừ app nhắn tin/mạng xã hội.
 */
class ParserCatalog(val parsers: List<BankNotificationParser>, val fallback: BankNotificationParser? = null) {

    fun find(packageName: String, title: String, text: String): BankNotificationParser? =
        parsers.firstOrNull { it.listensTo(packageName, title) && it.canParse(title, text) }
            ?: fallback?.takeIf { packageName !in CHAT_PACKAGES && it.canParse(title, text) }

    /** Lọc nhanh trước khi đọc nội dung thông báo. */
    fun watches(packageName: String): Boolean =
        if (fallback != null) packageName !in CHAT_PACKAGES else packageName in SMS_PACKAGES || parsers.any { packageName in it.packageNames }

    /** App ngân hàng có quy tắc riêng, hoặc SMS từ ngân hàng đã biết — không đọc được thì đáng báo cho người dùng. */
    fun isKnownBank(packageName: String, title: String): Boolean = parsers.any { it.listensTo(packageName, title) }

    private fun BankNotificationParser.listensTo(packageName: String, title: String): Boolean =
        packageName in packageNames ||
            (packageName in SMS_PACKAGES && smsSenders.any { compact(it) == compact(title) })

    companion object {
        /** App Tin nhắn phổ biến: SMS biến động số dư hiện dưới dạng thông báo có tiêu đề là tên người gửi. */
        val SMS_PACKAGES = setOf(
            "com.google.android.apps.messaging", "com.android.mms", "com.android.messaging",
            "com.samsung.android.messaging", "com.oneplus.mms", "com.coloros.mms",
        )

        /** Chat, mạng xã hội, email: người dùng có thể dán/chuyển tiếp thông báo ngân hàng ⇒ không dùng mẫu chung. */
        val CHAT_PACKAGES = setOf(
            "com.zing.zalo", "com.facebook.orca", "com.facebook.katana", "com.facebook.mlite", "org.telegram.messenger",
            "com.whatsapp", "com.viber.voip", "com.google.android.gm", "com.microsoft.office.outlook", "com.instagram.android",
            "com.ss.android.ugc.trill", "com.zhiliaoapp.musically", "jp.naver.line.android", "com.discord", "com.skype.raider",
        )

        /** Quy tắc trong [overrides] thay thế parser cùng `bankId` trong [base] và được xét trước. */
        fun merge(
            base: List<BankNotificationParser>,
            overrides: List<BankNotificationParser>,
            fallback: BankNotificationParser? = null,
        ): ParserCatalog {
            val ids = overrides.map { it.bankId }.toSet()
            return ParserCatalog(overrides + base.filterNot { it.bankId in ids }, fallback)
        }

        private fun compact(text: String) = text.filter(Char::isLetterOrDigit).lowercase()
    }
}

/** Đọc + kiểm tra tệp quy tắc JSON (assets hoặc tải từ xa). Quy tắc hỏng ⇒ cả tệp bị từ chối. */
object BankRulesLoader {
    const val MAX_BYTES = 256 * 1024
    private const val MAX_RULES = 100
    private const val MAX_PATTERN = 500
    private val ID = Regex("[a-z0-9_]{2,30}")
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(raw: String): AppResult<List<BankRule>> = try {
        require(raw.length <= MAX_BYTES) { "Tệp quy tắc quá lớn" }
        val file = json.decodeFromString(BankRuleFile.serializer(), raw)
        require(file.rules.size <= MAX_RULES) { "Quá nhiều quy tắc" }
        file.rules.forEach(::validate)
        AppResult.Success(file.rules)
    } catch (e: Exception) {
        AppResult.Failure(AppError.Validation(e.message?.take(120) ?: "Tệp quy tắc không hợp lệ"))
    }

    private fun validate(rule: BankRule) {
        require(ID.matches(rule.bankId)) { "bankId không hợp lệ" }
        require(rule.displayName.isNotBlank()) { "Thiếu displayName (${rule.bankId})" }
        require(rule.packageNames.isNotEmpty() || rule.smsSenders.isNotEmpty()) { "Thiếu packageNames/smsSenders (${rule.bankId})" }
        require("(?<amount>" in rule.amountPattern) { "amountPattern thiếu nhóm amount (${rule.bankId})" }
        listOfNotNull(rule.amountPattern, rule.timePattern, rule.accountPattern, rule.counterpartyPattern, rule.messagePattern)
            .forEach { pattern ->
                require(pattern.length <= MAX_PATTERN) { "Regex quá dài (${rule.bankId})" }
                Regex(pattern)
            }
        rule.timeFormats.forEach { DateTimeFormatter.ofPattern(it) }
    }
}
