package vn.smartfinance.domain.finance

import vn.smartfinance.domain.model.Transaction

/**
 * Gợi ý ghi chú từ lịch sử: ưu tiên ghi chú hay dùng với cùng danh mục, rồi đến dùng nhiều, rồi gần đây.
 * Chạy hoàn toàn trên máy, không gửi dữ liệu đi đâu.
 */
object NoteSuggester {

    fun suggest(history: List<Transaction>, categoryId: Long?, query: String, limit: Int = 5): List<String> {
        val normalizedQuery = TransactionFilters.normalize(query)
        return history
            .filter { !it.note.isNullOrBlank() }
            .groupBy { TransactionFilters.normalize(it.note.orEmpty()) }
            .filterKeys { key -> normalizedQuery.isEmpty() || (key.contains(normalizedQuery) && key != normalizedQuery) }
            .map { (_, items) -> Candidate(items, categoryId) }
            .sortedWith(
                compareByDescending<Candidate> { it.sameCategory }
                    .thenByDescending { it.count }
                    .thenByDescending { it.lastUsedAt },
            )
            .take(limit)
            .map { it.text }
    }

    private class Candidate(items: List<Transaction>, categoryId: Long?) {
        private val latest = items.maxBy { it.timestamp }
        val text: String = latest.note.orEmpty().trim()
        val count: Int = items.size
        val lastUsedAt: Long = latest.timestamp
        val sameCategory: Int = if (categoryId == null) 0 else items.count { it.categoryId == categoryId }
    }
}
