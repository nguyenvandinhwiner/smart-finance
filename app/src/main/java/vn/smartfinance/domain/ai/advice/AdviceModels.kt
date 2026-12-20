package vn.smartfinance.domain.ai.advice

import vn.smartfinance.domain.model.CategoryKind

/** Một ghi chú hay gặp trong danh mục và số lần xuất hiện (đã gộp chữ hoa/thường, dấu). */
data class NoteSample(val text: String, val count: Int)

/**
 * Số liệu một danh mục, tính trên máy (D100). Số tiền là trung bình/tháng, dương.
 * [groupAverage] = cha + các con (chỉ có ở danh mục cấp 1); ngân sách đặt cho cha tính theo số này.
 */
data class CategoryStat(
    val name: String,
    val parent: String?,
    val kind: CategoryKind,
    val monthlyAverage: Long,
    val groupAverage: Long,
    val transactionCount: Int,
    val budget: Long?,
    val notes: List<NoteSample>,
)

/** Đầu vào cho AI: CHỈ tên danh mục, số tổng hợp và ghi chú mẫu (qua PiiMasker trước khi lên cloud). */
data class AdviceInput(
    val months: Int,
    val monthlyIncome: Long,
    val monthlyExpense: Long,
    val categories: List<CategoryStat>,
) {
    val hasEnoughData: Boolean get() = categories.sumOf { it.transactionCount } >= MIN_TRANSACTIONS

    companion object {
        const val MIN_TRANSACTIONS = 10
    }
}

/**
 * Đề xuất thêm danh mục [name] dưới nhóm cha [parent] (có sẵn hoặc mới). Giao dịch đang ở [source]
 * có ghi chú chứa một trong [keywords] sẽ được chuyển sang danh mục mới nếu người dùng đồng ý.
 */
data class CategoryIdea(
    val parent: String,
    val name: String,
    val source: String,
    val keywords: List<String>,
    val reason: String,
)

/** Đề xuất hạn mức tháng [limit] (đồng) cho danh mục chi [category]. */
data class BudgetIdea(val category: String, val limit: Long, val reason: String)

data class AdvicePlan(
    val summary: String,
    val categories: List<CategoryIdea>,
    val budgets: List<BudgetIdea>,
) {
    companion object {
        val EMPTY = AdvicePlan("", emptyList(), emptyList())
    }
}
