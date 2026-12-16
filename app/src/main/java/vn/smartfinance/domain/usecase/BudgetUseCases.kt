package vn.smartfinance.domain.usecase

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.finance.BudgetCalculator
import vn.smartfinance.domain.finance.BudgetOverview
import vn.smartfinance.domain.model.Budget
import vn.smartfinance.domain.model.BudgetPeriod
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.repository.BudgetRepository
import vn.smartfinance.domain.repository.CategoryRepository
import vn.smartfinance.domain.repository.TransactionRepository
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject

/** Ngân sách tháng [month]: chỉ đọc giao dịch của tháng đó (index profileId + timestamp). */
class ObserveBudgetOverviewUseCase @Inject constructor(
    private val budgets: BudgetRepository,
    private val categories: CategoryRepository,
    private val transactions: TransactionRepository,
) {
    operator fun invoke(profileId: Long, month: YearMonth, today: LocalDate, zone: ZoneId): Flow<BudgetOverview> {
        val from = month.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val to = month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return combine(
            budgets.observeBudgets(profileId),
            categories.observeCategories(profileId),
            transactions.observeTransactions(profileId, from, to),
        ) { b, c, t -> BudgetCalculator.build(b, c, t, month, today, zone) }
    }
}

/**
 * Đặt/sửa hạn mức tháng cho một danh mục chi (null = tổng). Mỗi danh mục chỉ giữ một ngân sách tháng:
 * đặt lại thì cập nhật bản đang có (áp dụng cho mọi tháng, kể cả các tháng trước).
 */
class SetBudgetUseCase @Inject constructor(
    private val budgets: BudgetRepository,
    private val categories: CategoryRepository,
) {
    suspend operator fun invoke(profileId: Long, categoryId: Long?, limit: Long): AppResult<Long> {
        if (limit <= 0 || limit > MAX_LIMIT) return AppResult.Failure(AppError.Validation("Hạn mức phải lớn hơn 0"))
        if (categoryId != null) {
            val category = categories.observeCategories(profileId, includeHidden = true).first().firstOrNull { it.id == categoryId }
            if (category?.kind != CategoryKind.EXPENSE) return AppResult.Failure(AppError.Validation("Chỉ đặt ngân sách cho danh mục chi tiêu"))
        }
        val existing = budgets.observeBudgets(profileId).first()
            .filter { it.categoryId == categoryId && it.period == BudgetPeriod.MONTHLY }
            .minByOrNull { it.startAt }
        val budget = existing?.copy(limitAmount = limit)
            ?: Budget(profileId = profileId, categoryId = categoryId, limitAmount = limit, period = BudgetPeriod.MONTHLY, startAt = 0L)
        return budgets.save(budget)
    }

    private companion object {
        const val MAX_LIMIT = 1_000_000_000_000L
    }
}
