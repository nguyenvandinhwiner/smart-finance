package vn.smartfinance.data.ai.heuristic

import vn.smartfinance.domain.ai.AiContext
import vn.smartfinance.domain.ai.AiDraftEntry
import vn.smartfinance.domain.ai.WalletHint
import vn.smartfinance.domain.model.CategoryKind

/**
 * Tách câu nhập tự nhiên nhiều khoản (offline):
 * "Mời Quyết ăn chè 28k, cho anh Toàn mượn 500k mua trà xin nước cất chuyển thẻ"
 * ⇒ [28.000 Ăn Uống] + [500.000 Cho Vay, người: Toàn, ví thẻ].
 * Tách theo dấu phẩy/chấm phẩy/xuống dòng và "và/rồi" khi phía sau có số; đoạn không có số tiền gộp vào đoạn trước.
 */
internal object HeuristicEntryParser {

    fun parse(text: String, context: AiContext): List<AiDraftEntry> =
        segments(text).mapNotNull { segment -> entry(segment, context) }.take(MAX_ENTRIES)

    private fun segments(text: String): List<String> {
        val raw = text.split(SEPARATORS).map(String::trim).filter(String::isNotEmpty)
        val merged = mutableListOf<String>()
        raw.forEach { part ->
            if (HeuristicText.findAmount(part) == null && merged.isNotEmpty()) merged[merged.lastIndex] += " $part"
            else merged += part
        }
        return merged
    }

    private fun entry(segment: String, context: AiContext): AiDraftEntry? {
        val amount = HeuristicText.findAmount(segment) ?: return null
        val words = HeuristicText.words(segment)
        val kind = kindOf(words)
        val wallet = walletOf(words)
        val person = HeuristicCategorizer.person(segment, context.knownPeople)
            ?: if (kind.isDebt) debtPerson(segment, kind) else null
        val category = when {
            kind.isDebt -> DEBT_NAMES[kind]
            else -> HeuristicCategorizer.category(segment, kind == CategoryKind.INCOME, context)
        }
        return AiDraftEntry(amount.amount, kind, category, cleanNote(segment, amount.range), person, wallet)
    }

    private fun kindOf(words: String): CategoryKind = when {
        COLLECT.containsMatchIn(words) -> CategoryKind.COLLECT_DEBT
        REPAY.containsMatchIn(words) -> CategoryKind.REPAY_DEBT
        LEND.containsMatchIn(words) -> CategoryKind.LEND
        BORROW.containsMatchIn(words) -> CategoryKind.BORROW
        INCOME.containsMatchIn(words) -> CategoryKind.INCOME
        else -> CategoryKind.EXPENSE
    }

    private fun walletOf(words: String): WalletHint? = when {
        CARD.containsMatchIn(words) -> WalletHint.CARD
        HeuristicText.containsPhrase(words, "tien mat") -> WalletHint.CASH
        else -> null
    }

    /** Tên ngay sau "cho … mượn", "mượn của …", "trả nợ cho …", trước "… trả"; bỏ danh xưng anh/chị/em… */
    private fun debtPerson(segment: String, kind: CategoryKind): String? {
        val pattern = when (kind) {
            CategoryKind.LEND -> LEND_PERSON
            CategoryKind.BORROW -> BORROW_PERSON
            CategoryKind.REPAY_DEBT -> REPAY_PERSON
            else -> COLLECT_PERSON
        }
        val name = pattern.find(segment)?.groupValues?.get(1)?.trim() ?: return null
        val key = HeuristicText.words(name).trim()
        return name.takeIf { key.isNotEmpty() && key.split(' ').none { it in NOT_NAMES } }
    }

    /** Bỏ số tiền và cụm chỉ ví ("chuyển thẻ", "tiền mặt") khỏi ghi chú, viết hoa chữ đầu. */
    private fun cleanNote(segment: String, amountRange: IntRange): String? {
        val withoutAmount = segment.removeRange(amountRange)
        return WALLET_PHRASES.replace(withoutAmount, " ").replace(Regex("\\s+"), " ")
            .trim(' ', ',', '.', '-', ';', ':')
            .replaceFirstChar(Char::uppercaseChar)
            .takeIf(String::isNotEmpty)
    }

    private const val MAX_ENTRIES = 20
    private val SEPARATORS = Regex("""[,;\n]+|\s+(?:và|va|rồi|roi|xong|thêm|them)\s+(?=[^,;\n]*\d)""", RegexOption.IGNORE_CASE)

    private val COLLECT = Regex(""" (thu no|thu tien no|(tra|gui) (lai )?(no|tien( muon)?) (cho )?(minh|toi|em|tao)) """)
    private val REPAY = Regex(""" (tra no|tra (lai )?tien (muon|vay|no)|tra (lai )?(cho )?\w+ (tien muon|khoan vay)) """)
    private val LEND = Regex(""" (cho vay|cho( \w+){1,4} (muon|vay)|cho muon) """)
    private val BORROW = Regex(""" (di vay|vay (cua|tu)|muon (cua|tu)|muon tien|vay tien) """)
    private val INCOME = Regex(""" (luong|thuong|nhan duoc|duoc cho|duoc tang|ban duoc|thu nhap|li xi|lixi|hoan tien|cashback|tien lai) """)
    private val CARD = Regex(""" (chuyen the|qua the|bang the|quet the|chuyen khoan|ck|banking|the) """)

    private const val TITLES = "(?:anh|chị|chi|em|bạn|ban|cô|co|chú|chu|bác|bac|ông|ong|bà|ba|thằng|thang|con|cậu|cau|dì|di)"
    private const val NAME = """(\p{L}+(?:\s+\p{L}+){0,2}?)"""
    private val LEND_PERSON = Regex("""(?i)cho\s+(?:$TITLES\s+)?$NAME\s+(?:mượn|muon|vay)""")
    private val BORROW_PERSON = Regex("""(?i)(?:mượn|muon|vay)\s+(?:tiền\s+|tien\s+)?(?:của|cua|từ|tu)\s+(?:$TITLES\s+)?$NAME(?=\s|$|\d)""")
    private val REPAY_PERSON = Regex("""(?i)trả\s+(?:nợ\s+|no\s+|lại\s+|lai\s+)*(?:cho\s+)?(?:$TITLES\s+)?$NAME(?=\s|$|\d)""")
    private val COLLECT_PERSON = Regex("""(?i)(?:$TITLES\s+)?$NAME\s+(?:trả|tra|gửi|gui)\s""")
    private val NOT_NAMES = setOf("tien", "no", "minh", "toi", "em", "tao", "lai", "cho", "muon", "vay")
    private val WALLET_PHRASES =
        Regex("""(?i)(?<!\p{L})(?:(?:chuyển|chuyen|qua|bằng|bang|quẹt|quet)\s+(?:thẻ|the)|tiền mặt|tien mat)(?!\p{L})""")

    private val DEBT_NAMES = mapOf(
        CategoryKind.LEND to "Cho Vay", CategoryKind.BORROW to "Đi Vay",
        CategoryKind.COLLECT_DEBT to "Thu Nợ", CategoryKind.REPAY_DEBT to "Trả Nợ",
    )
}
