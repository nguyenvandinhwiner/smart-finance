package vn.smartfinance.data.ai.providers

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.ai.AiCategorization
import vn.smartfinance.domain.ai.AiContext
import vn.smartfinance.domain.ai.AiDraftEntry
import vn.smartfinance.domain.ai.CategorizeInput
import vn.smartfinance.domain.ai.WalletHint
import vn.smartfinance.domain.finance.TransactionFilters
import vn.smartfinance.domain.model.CategoryKind

/** Prompt, schema và bộ đọc phản hồi dùng chung cho Gemini và Claude. Phản hồi luôn được kiểm tra lại. */
internal object CloudPrompts {

    private const val PRIVACY = "Các token như [PERSON_1], [ACC_12], [CARD_1234], [REF], [BALANCE] là dữ liệu đã che: " +
        "giữ nguyên token khi cần nhắc tới, không đoán giá trị thật."

    val CATEGORIZE_SYSTEM = "Bạn phân loại giao dịch ngân hàng của người Việt vào ĐÚNG MỘT danh mục trong danh sách cho sẵn. " +
        "category: tên danh mục y hệt danh sách, chuỗi rỗng nếu không chắc. person: người liên quan nếu nội dung nhắc tới, " +
        "nếu không thì rỗng. clean_note: ghi chú ngắn tiếng Việt có dấu nói rõ tiền dùng vào việc gì, bỏ mã giao dịch/ký hiệu ngân hàng, " +
        "rỗng nếu không rõ. too_generic: true nếu nội dung chỉ kiểu 'chuyen tien', 'thanh toan QR' không biết dùng vào việc gì. $PRIVACY"

    val PARSE_SYSTEM = "Bạn tách câu nhập chi tiêu tiếng Việt thành danh sách giao dịch, mỗi khoản tiền một giao dịch. " +
        "amount: số đồng dương (28k = 28000, 1tr2 = 1200000). direction: expense (chi), income (thu), lend (cho người khác vay/mượn), " +
        "borrow (mình đi vay), collect_debt (người khác trả nợ mình), repay_debt (mình trả nợ). category: tên y hệt danh sách cho sẵn " +
        "hợp với direction, rỗng nếu không có. note: ghi chú ngắn có dấu, không chứa số tiền. person: người vay/nợ hoặc người được nhắc tới, " +
        "rỗng nếu không có. wallet: card nếu nói chuyển khoản/thẻ, cash nếu tiền mặt, none nếu không nói. $PRIVACY"

    val CATEGORIZE_SCHEMA = JsonSchema.Obj(
        listOf(
            "category" to JsonSchema.Str(), "person" to JsonSchema.Str(),
            "clean_note" to JsonSchema.Str(), "too_generic" to JsonSchema.Bool,
        ),
    )

    val PARSE_SCHEMA = JsonSchema.Obj(
        listOf(
            "entries" to JsonSchema.Arr(
                JsonSchema.Obj(
                    listOf(
                        "amount" to JsonSchema.Integer,
                        "direction" to JsonSchema.Str(DIRECTIONS.keys.toList()),
                        "category" to JsonSchema.Str(), "note" to JsonSchema.Str(), "person" to JsonSchema.Str(),
                        "wallet" to JsonSchema.Str(listOf("card", "cash", "none")),
                    ),
                ),
            ),
        ),
    )

    fun categorizeUser(input: CategorizeInput, context: AiContext): String = buildString {
        val kind = if (input.income) CategoryKind.INCOME else CategoryKind.EXPENSE
        appendLine("Danh mục: ${names(context, setOf(kind))}")
        appendLine("Chiều tiền: ${if (input.income) "tiền vào" else "tiền ra"}")
        appendLine("Nội dung: ${input.text.take(MAX_INPUT)}")
        input.counterparty?.let { appendLine("Người gửi/nhận: ${it.take(MAX_FIELD)}") }
    }

    fun parseUser(text: String, context: AiContext): String = buildString {
        appendLine("Danh mục chi: ${names(context, setOf(CategoryKind.EXPENSE))}")
        appendLine("Danh mục thu: ${names(context, setOf(CategoryKind.INCOME))}")
        appendLine("Câu nhập: ${text.take(MAX_INPUT)}")
    }

    fun readCategorization(json: String, context: AiContext): AppResult<AiCategorization> = decode<CategorizeDto, AiCategorization>(json) { dto ->
        AiCategorization(
            categoryName = known(dto.category, context),
            personName = dto.person.field(),
            cleanNote = dto.cleanNote.field(),
            tooGeneric = dto.tooGeneric,
        )
    }

    fun readEntries(json: String, context: AiContext): AppResult<List<AiDraftEntry>> = decode<EntriesDto, List<AiDraftEntry>>(json) { dto ->
        dto.entries.take(MAX_ENTRIES).mapNotNull { e ->
            val kind = DIRECTIONS[e.direction] ?: CategoryKind.EXPENSE
            AiDraftEntry(
                amount = e.amount.takeIf { it in 1..Money.MAX_AMOUNT } ?: return@mapNotNull null,
                kind = kind,
                categoryName = known(e.category, context),
                note = e.note.field(),
                personName = e.person.field(),
                wallet = when (e.wallet) { "card" -> WalletHint.CARD; "cash" -> WalletHint.CASH; else -> null },
            )
        }
    }

    private inline fun <reified D, R> decode(json: String, map: (D) -> R): AppResult<R> = try {
        AppResult.Success(map(JSON.decodeFromString<D>(json)))
    } catch (e: IllegalArgumentException) {
        AppResult.Failure(AppError.Validation("Phản hồi AI không đúng định dạng"))
    }

    private fun names(context: AiContext, kinds: Set<CategoryKind>) =
        context.categories.filter { it.kind in kinds }.joinToString(", ") { it.name }

    /** Chỉ nhận tên danh mục có thật trong hồ sơ (so không dấu). */
    private fun known(name: String, context: AiContext): String? {
        val key = TransactionFilters.normalize(name)
        return context.categories.firstOrNull { TransactionFilters.normalize(it.name) == key }?.name
    }

    private fun String.field(): String? = trim().take(MAX_FIELD).takeIf(String::isNotEmpty)

    private val DIRECTIONS: Map<String, CategoryKind>
        get() = mapOf(
            "expense" to CategoryKind.EXPENSE, "income" to CategoryKind.INCOME, "lend" to CategoryKind.LEND,
            "borrow" to CategoryKind.BORROW, "collect_debt" to CategoryKind.COLLECT_DEBT, "repay_debt" to CategoryKind.REPAY_DEBT,
        )

    private const val MAX_INPUT = 1_000
    private const val MAX_FIELD = 200
    private const val MAX_ENTRIES = 20
    private val JSON = Json { ignoreUnknownKeys = true; isLenient = true }

    @Serializable
    private data class CategorizeDto(
        val category: String = "",
        val person: String = "",
        @SerialName("clean_note") val cleanNote: String = "",
        @SerialName("too_generic") val tooGeneric: Boolean = false,
    )

    @Serializable
    private data class EntriesDto(val entries: List<EntryDto> = emptyList())

    @Serializable
    private data class EntryDto(
        val amount: Long = 0,
        val direction: String = "expense",
        val category: String = "",
        val note: String = "",
        val person: String = "",
        val wallet: String = "none",
    )
}
