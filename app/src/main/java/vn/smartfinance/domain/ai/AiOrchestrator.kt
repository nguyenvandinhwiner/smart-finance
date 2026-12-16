package vn.smartfinance.domain.ai

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.core.common.map
import vn.smartfinance.core.security.MaskedText
import vn.smartfinance.core.security.PiiMasker
import vn.smartfinance.domain.ai.chat.ChatFacts
import vn.smartfinance.domain.ai.chat.ChatMetric
import vn.smartfinance.domain.ai.chat.ChatPeriod
import vn.smartfinance.domain.ai.chat.ChatPeriodKind
import vn.smartfinance.domain.ai.chat.ChatQuery
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Chọn bộ xử lý AI và luôn trả được kết quả:
 * provider người dùng chọn → provider cloud còn lại có key → [AiProviderId.LOCAL_HEURISTIC] (offline).
 * - Mọi văn bản lên cloud đi qua [PiiMasker] TẠI ĐÂY (một điểm chặn duy nhất); token `[PERSON_n]` được
 *   khôi phục cục bộ trong phản hồi. Ví dụ lịch sử và danh sách người quen không bao giờ gửi đi.
 * - Lỗi `429` (hết hạn mức gói miễn phí) ⇒ tạm bỏ qua provider đó [COOLDOWN_MILLIS] để không gọi vô ích.
 * - Mất mạng/timeout/lỗi khác ⇒ chuyển provider kế tiếp; không exception nào thoát ra ngoài.
 */
@Singleton
class AiOrchestrator(
    providers: Set<AiProvider>,
    private val settings: AiSettingsRepository,
    private val clock: () -> Long,
) {
    @Inject
    constructor(providers: Set<@JvmSuppressWildcards AiProvider>, settings: AiSettingsRepository) :
        this(providers, settings, System::currentTimeMillis)

    private val byId = providers.associateBy { it.id }
    private val local = requireNotNull(byId[AiProviderId.LOCAL_HEURISTIC]) { "Thiếu LocalHeuristic provider" }
    private val cooldownUntil = ConcurrentHashMap<AiProviderId, Long>()

    suspend fun categorize(profileId: Long, input: CategorizeInput, context: AiContext): AiResult<AiCategorization> =
        withFallback(profileId, AiCategorization(null, null, null, tooGeneric = false)) { provider, endpoint ->
            if (!provider.requiresNetwork) return@withFallback provider.categorize(input, context, endpoint)
            val people = context.knownPeople + listOfNotNull(input.counterparty?.takeIf(::looksLikePersonName))
            val masked = PiiMasker.mask(input.text + SEPARATOR + input.counterparty.orEmpty(), people)
            val parts = masked.text.split(SEPARATOR, limit = 2)
            val safeInput = CategorizeInput(parts[0], parts.getOrNull(1)?.takeIf(String::isNotBlank), input.income)
            provider.categorize(safeInput, context.forCloud(), endpoint).map { it.restore(masked) }
        }

    suspend fun parseEntries(profileId: Long, text: String, context: AiContext): AiResult<List<AiDraftEntry>> =
        withFallback(profileId, emptyList()) { provider, endpoint ->
            if (!provider.requiresNetwork) return@withFallback provider.parseEntries(text, context, endpoint)
            val masked = PiiMasker.mask(text, context.knownPeople)
            provider.parseEntries(masked.text, context.forCloud(), endpoint).map { list ->
                list.map { it.copy(note = masked.restore(it.note), personName = masked.restore(it.personName)) }
            }
        }

    /** Hỏi đáp: câu hỏi (đã che tên người quen) ⇒ [ChatQuery]; token `[PERSON_n]` trong kết quả được khôi phục. */
    suspend fun planQuestion(profileId: Long, question: String, context: AiContext): AiResult<ChatQuery> =
        withFallback(profileId, ChatQuery(ChatMetric.UNKNOWN, ChatPeriod(ChatPeriodKind.THIS_MONTH))) { provider, endpoint ->
            if (!provider.requiresNetwork) return@withFallback provider.planQuestion(question, context, endpoint)
            val masked = PiiMasker.mask(question, context.knownPeople)
            provider.planQuestion(masked.text, context.forCloud(), endpoint).map { it.copy(personName = masked.restore(it.personName)) }
        }

    /** Hỏi đáp: chỉ gửi câu hỏi + dữ kiện tổng hợp (đã che) lên cloud; Offline trả câu trả lời dựng sẵn [ChatFacts.answer]. */
    suspend fun explain(profileId: Long, question: String, facts: ChatFacts, people: List<String>): AiResult<String> =
        withFallback(profileId, facts.answer) { provider, endpoint ->
            if (!provider.requiresNetwork) return@withFallback provider.explain(question, facts, endpoint)
            val masked = PiiMasker.mask(question + SEPARATOR + facts.lines.joinToString("\n"), people)
            val parts = masked.text.split(SEPARATOR, limit = 2)
            val safeFacts = ChatFacts(answer = "", lines = parts.getOrNull(1).orEmpty().lines())
            provider.explain(parts[0], safeFacts, endpoint).map { masked.restore(it) ?: it }
        }

    /** Nút "Kiểm tra kết nối": gọi thẳng provider (không fallback) để báo đúng lỗi cho người dùng. */
    suspend fun testConnection(provider: AiProviderId, endpoint: AiEndpoint): AppResult<Unit> {
        val target = byId[provider] ?: return AppResult.Failure(AppError.NotFound)
        val result = safely { target.ping(endpoint) }
        if (result is AppResult.Success) cooldownUntil.remove(provider)
        return result
    }

    private suspend fun <T> withFallback(
        profileId: Long,
        fallback: T,
        call: suspend (AiProvider, AiEndpoint?) -> AppResult<T>,
    ): AiResult<T> {
        for ((provider, endpoint) in cloudChain(profileId)) {
            if ((cooldownUntil[provider.id] ?: 0L) > clock()) continue
            when (val result = safely { call(provider, endpoint) }) {
                is AppResult.Success -> return AiResult(result.data, provider.id)
                is AppResult.Failure -> if (result.error.isRateLimit()) cooldownUntil[provider.id] = clock() + COOLDOWN_MILLIS
            }
        }
        val offline = safely { call(local, null) }
        return AiResult((offline as? AppResult.Success)?.data ?: fallback, AiProviderId.LOCAL_HEURISTIC)
    }

    private suspend fun cloudChain(profileId: Long): List<Pair<AiProvider, AiEndpoint>> {
        val current = try {
            settings.observe(profileId).first()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return emptyList()
        }
        val order = if (current.mode == AiMode.CLAUDE) listOf(AiProviderId.CLAUDE, AiProviderId.GEMINI)
        else listOf(AiProviderId.GEMINI, AiProviderId.CLAUDE)
        return order.mapNotNull { id ->
            val provider = byId[id] ?: return@mapNotNull null
            val config = current.of(id)?.takeIf { it.hasKey } ?: return@mapNotNull null
            settings.apiKey(profileId, id)?.takeIf(String::isNotBlank)?.let { provider to AiEndpoint(it, config) }
        }
    }

    private suspend fun <T> safely(block: suspend () -> AppResult<T>): AppResult<T> = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AppResult.Failure(AppError.Unknown(e))
    }

    private fun AiCategorization.restore(masked: MaskedText) =
        copy(personName = masked.restore(personName), cleanNote = masked.restore(cleanNote))

    private fun AiContext.forCloud() = copy(knownPeople = emptyList(), examples = emptyList())

    companion object {
        const val COOLDOWN_MILLIS = 60_000L
        private const val SEPARATOR = "\n---\n"
        private val BUSINESS_WORDS = setOf("CONG", "CTY", "TNHH", "JSC", "SHOP", "STORE", "MART", "BUS", "PAY", "BANK", "CO", "LTD")

        fun AppError.isRateLimit(): Boolean = this is AppError.Network && code == 429

        /** "NGUYEN VAN A" là tên người (che); "FUTABUSLINES", "CTY TNHH ABC" là đơn vị (giữ để AI phân loại). */
        fun looksLikePersonName(text: String): Boolean {
            val words = text.trim().split(Regex("\\s+"))
            return words.size in 2..5 && words.all { w -> w.all(Char::isLetter) } &&
                words.none { it.uppercase() in BUSINESS_WORDS }
        }
    }
}
