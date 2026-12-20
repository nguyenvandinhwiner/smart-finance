package vn.smartfinance.domain.finance

import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.ai.advice.AdviceInput
import vn.smartfinance.domain.ai.advice.AdvicePlan
import vn.smartfinance.domain.ai.advice.BudgetIdea
import vn.smartfinance.domain.ai.advice.CategoryIdea
import vn.smartfinance.domain.ai.advice.CategoryStat
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.Transaction

/** Danh mục mới đã đối chiếu với dữ liệu thật. [parentId] = null ⇒ tạo luôn nhóm cha [parentName]. */
data class CategorySuggestion(
    val name: String,
    val parentName: String,
    val parentId: Long?,
    val kind: CategoryKind,
    val sourceName: String?,
    val keywords: List<String>,
    val reason: String,
    /** Giao dịch trong danh mục nguồn có ghi chú khớp từ khoá — sẽ chuyển sang danh mục mới. */
    val matchedTransactionIds: List<Long>,
)

data class BudgetSuggestion(
    val categoryId: Long,
    val name: String,
    val limit: Long,
    val monthlyAverage: Long,
    val currentLimit: Long?,
    val reason: String,
)

data class AdviceResult(val summary: String, val categories: List<CategorySuggestion>, val budgets: List<BudgetSuggestion>) {
    val isEmpty: Boolean get() = categories.isEmpty() && budgets.isEmpty()
}

/** Tên hiển thị duy nhất gửi cho AI: "Cha › Con" hoặc tên nhóm. AI phải trả lại đúng chuỗi này. */
fun CategoryStat.label(): String = parent?.let { "$it › $name" } ?: name

/**
 * Kiểm tra lại mọi đề xuất của AI (D100) — AI chỉ gợi ý, app quyết định: bỏ tên trùng/không hợp lệ,
 * danh mục cha phải là cấp 1 (cây 2 cấp), hạn mức chỉ cho danh mục chi có lịch sử và bị kẹp trong
 * [MIN_RATIO_PERCENT]–[MAX_RATIO_PERCENT]% mức chi trung bình, làm tròn [ROUND_TO] đồng.
 */
object AdviceReview {
    const val MAX_CATEGORIES = 8
    const val MAX_BUDGETS = 12
    const val MAX_NAME = 40
    private const val MAX_REASON = 160
    private const val MAX_KEYWORDS = 5
    private const val MIN_KEYWORD = 3
    const val ROUND_TO = 10_000L
    const val MIN_RATIO_PERCENT = 50L
    const val MAX_RATIO_PERCENT = 150L
    private const val PERCENT = 100L

    fun review(plan: AdvicePlan, input: AdviceInput, categories: List<Category>, transactions: List<Transaction>): AdviceResult {
        val tree = Tree(categories.filter { !it.hidden })
        val seen = mutableSetOf<String>()
        val ideas = plan.categories.mapNotNull { idea ->
            resolve(idea, tree, transactions)?.takeIf { seen.add(key(it.parentName) + "/" + key(it.name)) }
        }.take(MAX_CATEGORIES)
        val stats = input.categories.associateBy { key(it.label()) }
        val budgets = plan.budgets.mapNotNull { resolveBudget(it, tree, stats) }.distinctBy { it.categoryId }.take(MAX_BUDGETS)
        return AdviceResult(plan.summary.trim().take(MAX_REASON * 2), ideas, budgets)
    }

    /** Gợi ý ngân sách khi không có AI cloud: các nhóm chi lớn, hạn mức thấp hơn 10% so với trung bình. */
    fun offlinePlan(input: AdviceInput): AdvicePlan {
        val groups = input.categories
            .filter { it.kind == CategoryKind.EXPENSE && it.parent == null && it.groupAverage >= OFFLINE_MIN_AVERAGE }
            .sortedByDescending { it.groupAverage }
            .take(OFFLINE_BUDGETS)
        val budgets = groups.map { s ->
            BudgetIdea(s.label(), s.groupAverage * OFFLINE_PERCENT / PERCENT,
                "Trung bình ${Money.compact(s.groupAverage)}/tháng trong ${input.months} tháng; giảm 10% để có thêm tiền tiết kiệm")
        }
        val summary = if (budgets.isEmpty()) "" else
            "Chi tiêu trung bình ${Money.compact(input.monthlyExpense)}/tháng. Hạn mức gợi ý dựa trên mức chi thực tế của bạn."
        return AdvicePlan(summary, emptyList(), budgets)
    }

    private fun resolve(idea: CategoryIdea, tree: Tree, transactions: List<Transaction>): CategorySuggestion? {
        val name = idea.name.trim()
        if (name.isEmpty() || name.length > MAX_NAME || tree.byKey(name) != null) return null
        val source = idea.source.takeIf(String::isNotBlank)?.let { tree.byLabel(it) }
        val named = idea.parent.trim().takeIf(String::isNotEmpty)?.let { tree.byLabel(it) }
        val parent = (named ?: source)?.let { tree.topOf(it) }
        val parentName = parent?.name ?: idea.parent.trim().take(MAX_NAME)
        if (parentName.isEmpty() || key(parentName) == key(name)) return null
        if (parent == null && tree.byKey(parentName) != null) return null
        val kind = parent?.kind ?: source?.kind ?: CategoryKind.EXPENSE
        if (kind != CategoryKind.EXPENSE && kind != CategoryKind.INCOME) return null
        val keywords = idea.keywords.map { key(it).replace(NON_WORD, " ").trim() }
            .filter { it.length >= MIN_KEYWORD }.distinct().take(MAX_KEYWORDS)
        val matched = source?.let { src ->
            transactions.filter { it.categoryId == src.id && matches(it.note, keywords) }.map { it.id }
        }.orEmpty()
        return CategorySuggestion(name, parentName, parent?.id, kind, source?.let(tree::label), keywords, idea.reason.trim().take(MAX_REASON), matched)
    }

    private fun resolveBudget(idea: BudgetIdea, tree: Tree, stats: Map<String, CategoryStat>): BudgetSuggestion? {
        val category = tree.byLabel(idea.category)?.takeIf { it.kind == CategoryKind.EXPENSE } ?: return null
        val stat = stats[key(tree.label(category))] ?: return null
        val average = if (category.parentId == null) stat.groupAverage else stat.monthlyAverage
        if (average <= 0) return null
        val limit = clampLimit(idea.limit, average)
        if (limit == stat.budget) return null
        return BudgetSuggestion(category.id, tree.label(category), limit, average, stat.budget, idea.reason.trim().take(MAX_REASON))
    }

    /** Kẹp quanh mức chi trung bình rồi làm tròn lên bội số [ROUND_TO]. */
    fun clampLimit(limit: Long, average: Long): Long {
        val bounded = limit.coerceIn(average * MIN_RATIO_PERCENT / PERCENT, average * MAX_RATIO_PERCENT / PERCENT)
        return ((bounded + ROUND_TO - 1) / ROUND_TO * ROUND_TO).coerceAtLeast(ROUND_TO)
    }

    /** Khớp theo cụm từ trọn vẹn trên dạng không dấu ("ca phe" khớp "Cà phê sáng", "ca" không khớp "cafe"). */
    fun matches(note: String?, keywords: List<String>): Boolean {
        if (note.isNullOrBlank() || keywords.isEmpty()) return false
        val text = " ${key(note).replace(NON_WORD, " ").replace(SPACES, " ")} "
        return keywords.any { " $it " in text }
    }

    private fun key(text: String) = TransactionFilters.normalize(text)

    private class Tree(val all: List<Category>) {
        private val byId = all.associateBy { it.id }
        fun label(c: Category): String = c.parentId?.let { byId[it]?.name }?.let { "$it › ${c.name}" } ?: c.name
        fun byKey(name: String): Category? = all.firstOrNull { key(it.name) == key(name) }
        /** Ưu tiên khớp nhãn đầy đủ "Cha › Con", sau đó tên riêng (ưu tiên nhóm cấp 1). */
        fun byLabel(text: String): Category? = all.firstOrNull { key(label(it)) == key(text) }
            ?: all.filter { key(it.name) == key(text) }.minByOrNull { if (it.parentId == null) 0 else 1 }
        fun topOf(c: Category): Category = c.parentId?.let { byId[it] } ?: c
        private fun key(text: String) = TransactionFilters.normalize(text)
    }

    private const val OFFLINE_MIN_AVERAGE = 100_000L
    private const val OFFLINE_BUDGETS = 8
    private const val OFFLINE_PERCENT = 90L
    private val NON_WORD = Regex("[^a-z0-9]+")
    private val SPACES = Regex("\\s+")
}
