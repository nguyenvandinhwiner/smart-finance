package vn.smartfinance.domain.usecase

import kotlinx.coroutines.flow.first
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.ai.AiOrchestrator
import vn.smartfinance.domain.ai.AiProviderId
import vn.smartfinance.domain.finance.AdviceResult
import vn.smartfinance.domain.finance.AdviceReview
import vn.smartfinance.domain.finance.AdviceStats
import vn.smartfinance.domain.finance.CategorySuggestion
import vn.smartfinance.domain.finance.TransactionFilters
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.repository.BudgetRepository
import vn.smartfinance.domain.repository.CategoryRepository
import vn.smartfinance.domain.repository.TransactionRepository
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject

data class AdviceOutcome(
    val result: AdviceResult,
    /** Bộ xử lý đã tạo gợi ý (LOCAL_HEURISTIC = luật trên máy). */
    val provider: AiProviderId,
    /** Lỗi của AI cloud nếu đã thử mà phải dùng luật trên máy. */
    val cloudError: AppError?,
    val notEnoughData: Boolean,
    val months: Int,
)

/**
 * Gợi ý danh mục cha–con & ngân sách (D100): tính số liệu trên máy ([AdviceStats]) → AI đề xuất qua
 * [AiOrchestrator] (đã che PII, tự về luật offline khi lỗi) → [AdviceReview] kiểm tra lại với dữ liệu thật.
 */
class GenerateAdviceUseCase @Inject constructor(
    private val transactions: TransactionRepository,
    private val categories: CategoryRepository,
    private val budgets: BudgetRepository,
    private val ai: AiOrchestrator,
) {
    suspend operator fun invoke(profileId: Long, zone: ZoneId, month: YearMonth = YearMonth.now(zone)): AdviceOutcome {
        val cats = categories.observeCategories(profileId, includeHidden = true).first()
        val txs = transactions.observeTransactions(profileId, 0L, Long.MAX_VALUE).first()
        val input = AdviceStats.build(txs, cats, budgets.observeBudgets(profileId).first(), month, zone)
        val empty = AdviceResult("", emptyList(), emptyList())
        if (!input.hasEnoughData) return AdviceOutcome(empty, AiProviderId.LOCAL_HEURISTIC, null, notEnoughData = true, input.months)
        val people = txs.mapNotNull { it.personName?.trim()?.takeIf(String::isNotEmpty) }.distinctBy(TransactionFilters::normalize)
        val plan = ai.advise(profileId, input, people)
        val result = AdviceReview.review(plan.value, input, cats, txs)
        return AdviceOutcome(result, plan.provider, plan.cloudError, notEnoughData = false, input.months)
    }
}

/**
 * Thêm danh mục được gợi ý (tạo nhóm cha nếu cần) rồi chuyển các giao dịch khớp sang danh mục mới.
 * Trả số giao dịch đã chuyển.
 */
class ApplyCategorySuggestionUseCase @Inject constructor(
    private val categories: CategoryRepository,
    private val transactions: TransactionRepository,
) {
    suspend operator fun invoke(profileId: Long, suggestion: CategorySuggestion): AppResult<Int> {
        val all = categories.observeCategories(profileId, includeHidden = true).first()
        if (all.any { same(it.name, suggestion.name) }) return AppResult.Failure(AppError.Validation("Danh mục \"${suggestion.name}\" đã có"))
        val parent = suggestion.parentId?.let { id -> all.firstOrNull { it.id == id } }
        val parentId = parent?.id ?: when (val created = categories.save(newParent(profileId, suggestion, all))) {
            is AppResult.Success -> created.data
            is AppResult.Failure -> return created
        }
        val child = Category(
            profileId = profileId, parentId = parentId, name = suggestion.name.trim(), kind = suggestion.kind,
            color = parent?.color ?: DEFAULT_COLOR, icon = parent?.icon ?: DEFAULT_ICON,
            sortOrder = (all.filter { it.parentId == parentId }.maxOfOrNull { it.sortOrder } ?: 0) + 1,
        )
        val childId = when (val saved = categories.save(child)) {
            is AppResult.Success -> saved.data
            is AppResult.Failure -> return saved
        }
        return transactions.recategorize(profileId, suggestion.matchedTransactionIds, childId)
    }

    private fun newParent(profileId: Long, s: CategorySuggestion, all: List<Category>) = Category(
        profileId = profileId, name = s.parentName.trim().take(AdviceReview.MAX_NAME), kind = s.kind,
        color = DEFAULT_COLOR, icon = DEFAULT_ICON,
        sortOrder = (all.filter { it.parentId == null }.maxOfOrNull { it.sortOrder } ?: 0) + 1,
    )

    private fun same(a: String, b: String) = TransactionFilters.normalize(a) == TransactionFilters.normalize(b)

    private companion object {
        const val DEFAULT_COLOR = "#95A5A6"
        const val DEFAULT_ICON = "more_horiz"
    }
}
