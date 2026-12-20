package vn.smartfinance.data.ai.heuristic

import vn.smartfinance.domain.ai.advice.AdviceInput
import vn.smartfinance.domain.ai.advice.AdvicePlan
import vn.smartfinance.domain.ai.advice.CategoryIdea
import vn.smartfinance.domain.finance.AdviceReview
import vn.smartfinance.domain.finance.TransactionFilters
import vn.smartfinance.domain.finance.label
import vn.smartfinance.domain.model.CategoryKind

/**
 * Gợi ý danh mục & ngân sách khi không có AI cloud (D100): ghi chú trong một danh mục chi khớp từ khoá của một
 * danh mục mẫu mà người dùng chưa có (vd nhiều "cà phê" trong "Thiết Yếu") ⇒ gợi ý tách thành danh mục con;
 * ngân sách theo [AdviceReview.offlinePlan].
 */
internal object HeuristicAdvisor {
    private const val MIN_NOTES = 3
    private const val MAX_IDEAS = 6
    private const val MAX_EXAMPLE = 30

    fun advise(input: AdviceInput): AdvicePlan {
        val existing = input.categories.map { TransactionFilters.normalize(it.name) }.toSet()
        val ideas = input.categories.filter { it.kind == CategoryKind.EXPENSE }.flatMap { stat ->
            stat.notes.mapNotNull { note -> match(note.text)?.let { (category, keyword) -> Triple(category, keyword, note) } }
                .groupBy { it.first }
                .filterKeys { TransactionFilters.normalize(it) !in existing }
                .mapNotNull { (category, hits) ->
                    val count = hits.sumOf { it.third.count }
                    if (count < MIN_NOTES) return@mapNotNull null
                    CategoryIdea(
                        parent = stat.parent ?: stat.name,
                        name = category,
                        source = stat.label(),
                        keywords = hits.map { it.second }.distinct(),
                        reason = "$count giao dịch trong \"${stat.label()}\" là $category (vd \"${hits.first().third.text.take(MAX_EXAMPLE)}\")",
                    ) to count
                }
        }.sortedByDescending { it.second }.map { it.first }.distinctBy { it.name }.take(MAX_IDEAS)
        return AdviceReview.offlinePlan(input).copy(categories = ideas)
    }

    /** Danh mục mẫu + từ khoá dài nhất khớp với ghi chú. */
    private fun match(note: String): Pair<String, String>? {
        val words = HeuristicText.words(note)
        return KeywordDictionary.EXPENSE.entries
            .filter { HeuristicText.containsPhrase(words, it.key) }
            .maxByOrNull { it.key.length }
            ?.let { it.value to it.key }
    }
}
