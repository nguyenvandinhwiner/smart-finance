package vn.smartfinance.domain.usecase

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import vn.smartfinance.domain.ai.AiCategoryOption
import vn.smartfinance.domain.ai.AiContext
import vn.smartfinance.domain.ai.AiOrchestrator
import vn.smartfinance.domain.ai.AiProviderId
import vn.smartfinance.domain.ai.chat.ChatData
import vn.smartfinance.domain.ai.chat.ChatMetric
import vn.smartfinance.domain.ai.chat.ChatQuestionParser
import vn.smartfinance.domain.ai.chat.ChatReply
import vn.smartfinance.domain.ai.chat.FinanceQueryEngine
import vn.smartfinance.domain.finance.DebtBookBuilder
import vn.smartfinance.domain.model.CategoryKind
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

/**
 * Trợ lý Hỏi đáp trên dữ liệu thật (Bước 7, D39):
 * câu hỏi ⇒ [AiOrchestrator.planQuestion] (AI hoặc từ khoá offline) ⇒ [FinanceQueryEngine] tính trên dữ liệu Room
 * ⇒ [AiOrchestrator.explain] diễn giải. Số liệu luôn do app tính; AI không đọc giao dịch thô.
 */
class AnswerFinanceQuestionUseCase @Inject constructor(
    private val reportSource: ObserveReportSourceUseCase,
    private val portfolio: ObservePortfolioUseCase,
    private val ai: AiOrchestrator,
) {
    suspend operator fun invoke(profileId: Long, question: String, zone: ZoneId): ChatReply {
        val q = question.trim().take(MAX_QUESTION)
        if (q.isEmpty()) return ChatReply(FinanceQueryEngine.HELP, AiProviderId.LOCAL_HEURISTIC, emptyList())
        val data = try {
            load(profileId, zone)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return ChatReply("Không đọc được dữ liệu, vui lòng thử lại.", AiProviderId.LOCAL_HEURISTIC, emptyList())
        }
        val people = data.debts.map { it.displayName }.filter { it != DebtBookBuilder.UNKNOWN_PERSON }
        val context = AiContext(
            categories = data.categories.filter { it.kind == CategoryKind.EXPENSE || it.kind == CategoryKind.INCOME }
                .map { AiCategoryOption(it.name, it.kind) }.distinctBy { it.name to it.kind },
            knownPeople = people,
        )
        val planned = ai.planQuestion(profileId, q, context)
        // Cloud không hiểu ⇒ thử bộ từ khoá offline trước khi báo "không hiểu".
        val query = planned.value.takeIf { it.metric != ChatMetric.UNKNOWN }
            ?: ChatQuestionParser.parse(q, context.categories.map { it.name }, people)
        val facts = FinanceQueryEngine.run(query, data, LocalDate.now(zone), zone)
        if (!facts.found) return ChatReply(facts.answer, AiProviderId.LOCAL_HEURISTIC, facts.lines)
        val explained = ai.explain(profileId, q, facts, people)
        return ChatReply(explained.value.ifBlank { facts.answer }, explained.provider, facts.lines)
    }

    private suspend fun load(profileId: Long, zone: ZoneId): ChatData =
        combine(reportSource(profileId), portfolio(profileId, zone)) { source, summary ->
            val categories = source.categories.associateBy { it.id }
            val debtTx = source.transactions.filter { categories[it.categoryId]?.kind?.isDebt == true }
            val debts = DebtBookBuilder.build(debtTx, categories, source.accounts.associate { it.id to it.type })
            ChatData(source.transactions, source.categories, debts, summary.total, summary.invested)
        }.first()

    private companion object {
        const val MAX_QUESTION = 300
    }
}
