package vn.smartfinance.data.bank

import vn.smartfinance.domain.model.CapturedTransaction
import vn.smartfinance.domain.model.TransactionSource
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs

/** Bộ máy chung chạy một [BankRule]; mọi parser có sẵn lẫn quy tắc JSON đều dùng lớp này. */
class RuleBasedParser(
    private val rule: BankRule,
    private val zone: ZoneId = ZoneId.systemDefault(),
) : BankNotificationParser {
    override val bankId: String = rule.bankId
    override val displayName: String = rule.displayName
    override val packageNames: Set<String> = rule.packageNames.toSet()
    override val smsSenders: Set<String> = rule.smsSenders.toSet()

    private val amount = compile(rule.amountPattern)
    private val time = rule.timePattern?.let(::compile)
    private val account = rule.accountPattern?.let(::compile)
    private val counterparty = rule.counterpartyPattern?.let(::compile)
    private val message = rule.messagePattern?.let(::compile)
    private val formatters = rule.timeFormats.map { DateTimeFormatter.ofPattern(it) }
    private val keywords = rule.keywords.map(::lowerFold)
    private val incoming = rule.incomingKeywords.map(::lowerFold)
    private val outgoing = rule.outgoingKeywords.map(::lowerFold)

    override fun canParse(title: String, text: String): Boolean {
        val folded = BankText.fold(join(title, text))
        val lower = folded.lowercase()
        return (keywords.isEmpty() || keywords.any(lower::contains)) && amount.containsMatchIn(folded)
    }

    override fun parse(title: String, text: String, postedAt: Long): CapturedTransaction? {
        val original = join(title, text)
        val folded = BankText.fold(original)
        val amountMatch = amount.find(folded) ?: return null
        val value = amountMatch.named("amount")?.value?.let(BankText::parseAmount) ?: return null
        val messageRange = message?.find(folded)?.named("msg")?.range
        val sign = signOf(amountMatch.named("sign")?.value, folded, messageRange) ?: return null
        return CapturedTransaction(
            bankId = bankId,
            bankName = displayName,
            amount = sign * value,
            timestamp = parseTime(folded, postedAt),
            accountHint = BankText.accountHint(account?.find(folded)?.named("acc")?.value),
            counterparty = BankText.cleanName(counterparty?.find(folded)?.named("name")?.range?.let(original::substring)),
            message = BankText.cleanMessage(messageRange?.let(original::substring)),
            source = TransactionSource.NOTIFICATION,
        )
    }

    /** Dấu tường minh (+/-) thắng; nếu không có thì xét từ khoá chiều tiền, bỏ qua phần lời nhắn. */
    private fun signOf(explicit: String?, folded: String, messageRange: IntRange?): Long? {
        when (explicit?.trim()) {
            "+" -> return 1
            "-", "−" -> return -1
        }
        val body = (messageRange?.let { folded.replaceRange(it, " ") } ?: folded).lowercase()
        return when {
            incoming.any(body::contains) -> 1
            outgoing.any(body::contains) -> -1
            else -> null
        }
    }

    /** Giờ trong nội dung nếu đọc được và lệch giờ đăng không quá 36 giờ; ngược lại dùng giờ đăng. */
    private fun parseTime(folded: String, postedAt: Long): Long {
        val raw = time?.find(folded)?.named("time")?.value?.replace(SPACES, " ")?.trim() ?: return postedAt
        val parsed = formatters.firstNotNullOfOrNull { formatter ->
            runCatching { LocalDateTime.parse(raw, formatter).atZone(zone).toInstant().toEpochMilli() }.getOrNull()
        } ?: return postedAt
        return if (abs(parsed - postedAt) <= MAX_CLOCK_SKEW) parsed else postedAt
    }

    private companion object {
        const val MAX_TEXT = 1_000
        const val MAX_CLOCK_SKEW = 36 * 60 * 60 * 1000L
        val SPACES = Regex("\\s+")

        fun compile(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)
        fun lowerFold(text: String) = BankText.fold(text).lowercase()

        /** Giới hạn độ dài để regex từ cấu hình ngoài không chạy quá lâu. */
        fun join(title: String, text: String) = "$title\n$text".take(MAX_TEXT)

        /** Nhóm có tên; null nếu nhóm không tồn tại trong pattern hoặc không tham gia khớp. */
        fun MatchResult.named(name: String): MatchGroup? =
            runCatching { (groups as? MatchNamedGroupCollection)?.get(name) }.getOrNull()
    }
}
