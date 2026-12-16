package vn.smartfinance.data.ai.providers

import vn.smartfinance.core.common.AppResult
import vn.smartfinance.data.ai.heuristic.HeuristicCategorizer
import vn.smartfinance.data.ai.heuristic.HeuristicEntryParser
import vn.smartfinance.domain.ai.AiCategorization
import vn.smartfinance.domain.ai.AiContext
import vn.smartfinance.domain.ai.AiDraftEntry
import vn.smartfinance.domain.ai.AiEndpoint
import vn.smartfinance.domain.ai.AiProvider
import vn.smartfinance.domain.ai.AiProviderId
import vn.smartfinance.domain.ai.CategorizeInput
import vn.smartfinance.domain.ai.chat.ChatFacts
import vn.smartfinance.domain.ai.chat.ChatQuery
import vn.smartfinance.domain.ai.chat.ChatQuestionParser
import vn.smartfinance.domain.finance.GenericNoteDetector
import javax.inject.Inject

/**
 * Chế độ Offline / Fallback: luôn chạy được (không mạng, chưa có key, cloud báo 429).
 * Khớp từ khoá + học từ lịch sử giao dịch trong Room (qua [AiContext.examples]); không gửi dữ liệu đi đâu.
 */
class LocalHeuristicAiProvider @Inject constructor() : AiProvider {
    override val id = AiProviderId.LOCAL_HEURISTIC
    override val requiresNetwork = false

    override suspend fun categorize(input: CategorizeInput, context: AiContext, endpoint: AiEndpoint?): AppResult<AiCategorization> {
        val text = listOfNotNull(input.text, input.counterparty).joinToString(" ")
        return AppResult.Success(
            AiCategorization(
                categoryName = HeuristicCategorizer.category(text, input.income, context),
                personName = HeuristicCategorizer.person(text, context.knownPeople),
                cleanNote = null,
                tooGeneric = GenericNoteDetector.isGeneric(input.text, input.counterparty),
            ),
        )
    }

    override suspend fun parseEntries(text: String, context: AiContext, endpoint: AiEndpoint?): AppResult<List<AiDraftEntry>> =
        AppResult.Success(HeuristicEntryParser.parse(text, context))

    override suspend fun planQuestion(question: String, context: AiContext, endpoint: AiEndpoint?): AppResult<ChatQuery> =
        AppResult.Success(ChatQuestionParser.parse(question, context.categories.map { it.name }, context.knownPeople))

    override suspend fun explain(question: String, facts: ChatFacts, endpoint: AiEndpoint?): AppResult<String> =
        AppResult.Success(facts.answer)

    override suspend fun ping(endpoint: AiEndpoint): AppResult<Unit> = AppResult.Success(Unit)
}
