package vn.smartfinance.data.ai.heuristic

import vn.smartfinance.domain.ai.AiContext
import vn.smartfinance.domain.ai.LabeledNote
import vn.smartfinance.domain.finance.TransactionFilters
import vn.smartfinance.domain.model.CategoryKind

/**
 * Phân loại offline: (1) học từ lịch sử ghi chú đã gán danh mục của chính người dùng, (2) từ điển từ khoá,
 * (3) nhận diện người quen trong `__person__`. Thuần Kotlin, chạy trên JVM test.
 */
internal object HeuristicCategorizer {

    fun category(text: String, income: Boolean, context: AiContext): String? {
        val allowed = context.categories
            .filter { if (income) it.kind == CategoryKind.INCOME else it.kind == CategoryKind.EXPENSE }
            .associateBy { TransactionFilters.normalize(it.name) }
        if (allowed.isEmpty()) return null
        learned(text, context.examples, allowed.keys)?.let { key -> return allowed[key]?.name }
        val keyword = KeywordDictionary.match(HeuristicText.words(text), income) ?: return null
        return allowed[TransactionFilters.normalize(keyword)]?.name
    }

    /** Người quen xuất hiện nguyên từ trong [text] (tên dài khớp trước), trả về đúng cách viết đã lưu. */
    fun person(text: String, knownPeople: List<String>): String? {
        val words = HeuristicText.words(text)
        return knownPeople.filter { it.isNotBlank() }
            .sortedByDescending(String::length)
            .firstOrNull { HeuristicText.containsPhrase(words, HeuristicText.words(it).trim()) }
            ?.trim()
    }

    /**
     * Bỏ phiếu theo độ giống từ giữa [text] và từng ghi chú cũ. Chỉ nhận khi đủ mạnh
     * (trùng hẳn một ghi chú, hoặc nhiều ghi chú cùng chỉ một danh mục) để không lấn át từ điển.
     */
    private fun learned(text: String, examples: List<LabeledNote>, allowedKeys: Set<String>): String? {
        val tokens = HeuristicText.tokens(text)
        if (tokens.isEmpty()) return null
        val scores = HashMap<String, Double>()
        examples.forEach { example ->
            val key = TransactionFilters.normalize(example.categoryName)
            if (key !in allowedKeys) return@forEach
            val noteTokens = HeuristicText.tokens(example.note)
            val overlap = tokens.count { it in noteTokens }
            if (overlap == 0) return@forEach
            scores.merge(key, overlap.toDouble() / maxOf(tokens.size, noteTokens.size), Double::plus)
        }
        val best = scores.maxByOrNull { it.value } ?: return null
        val share = best.value / scores.values.sum()
        return best.key.takeIf { best.value >= MIN_SCORE && share >= MIN_SHARE }
    }

    private const val MIN_SCORE = 0.6
    private const val MIN_SHARE = 0.6
}
