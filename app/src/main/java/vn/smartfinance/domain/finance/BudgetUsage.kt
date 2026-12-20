package vn.smartfinance.domain.finance

/** Mức dùng hạn mức, chỉ theo tỷ lệ đã chi (không xét số ngày đã qua trong tháng). */
enum class BudgetUsageLevel { NORMAL, NEAR_LIMIT, OVER }

object BudgetUsage {
    /** Từ 80% hạn mức trở lên là sắp chạm hạn mức. */
    const val NEAR_LIMIT_RATIO = 0.8

    fun level(ratio: Double): BudgetUsageLevel = when {
        ratio > 1.0 -> BudgetUsageLevel.OVER
        ratio >= NEAR_LIMIT_RATIO -> BudgetUsageLevel.NEAR_LIMIT
        else -> BudgetUsageLevel.NORMAL
    }
}
