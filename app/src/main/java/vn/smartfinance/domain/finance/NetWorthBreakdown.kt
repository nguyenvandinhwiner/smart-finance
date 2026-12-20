package vn.smartfinance.domain.finance

import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.Transaction
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** Tài sản ròng cuối một tháng, tách lớp: Ví, Tiết Kiệm, Đầu tư, Sổ nợ ròng (phải thu − phải trả). */
data class NetWorthLayers(val end: LocalDate, val wallets: Long, val savings: Long, val debt: Long, val investments: Long = 0) {
    val total: Long get() = wallets + savings + investments + debt
}

/** Tỷ lệ nợ / tài sản (%) và số tháng chi tiêu mà tiền mặt + tiết kiệm đủ trả (quỹ khẩn cấp). */
data class FinancialHealth(val debtRatioPercent: Double?, val emergencyMonths: Double?) {
    val debtStatus: String?
        get() = debtRatioPercent?.let { p ->
            when {
                p < 10 -> "Rất an toàn"
                p < 30 -> "An toàn"
                p < 50 -> "Cần chú ý"
                else -> "Rủi ro cao"
            }
        }

    val emergencyStatus: String?
        get() = emergencyMonths?.let { m ->
            when {
                m >= EMERGENCY_TARGET_MONTHS -> "Vượt mục tiêu ($EMERGENCY_TARGET_MONTHS tháng)"
                m >= EMERGENCY_MIN_MONTHS -> "Đạt mức tối thiểu"
                else -> "Cần bổ sung"
            }
        }

    companion object {
        const val EMERGENCY_TARGET_MONTHS = 6
        const val EMERGENCY_MIN_MONTHS = 3
    }
}

/**
 * Lịch sử Tài Sản Ròng theo lớp, tính lùi từ số hiện tại như [TrendCalculator.netWorthHistory]:
 * giao dịch ở ví/sổ tiết kiệm đổi lớp tương ứng; giao dịch nợ ở ví thật còn đổi lớp Sổ nợ một lượng ngược dấu
 * (tiền ra ví = phải thu tăng); giao dịch trong tài khoản Sổ Nợ chỉ đổi lớp Sổ nợ. Lớp Đầu tư theo [InvestmentHistory].
 * Tháng cuối vì vậy khớp đúng Tổng Tài Sản Ròng hiện tại = [PortfolioSummary.total].
 */
object NetWorthBreakdown {

    fun history(
        current: NetWorth,
        transactions: List<Transaction>,
        categories: List<Category>,
        accounts: List<Account>,
        months: Int?,
        today: LocalDate,
        zone: ZoneId,
        holdings: List<Holding> = emptyList(),
        monthEnd: Map<YearMonth, Long> = emptyMap(),
    ): List<NetWorthLayers> {
        val sales = InvestmentHistory.sales(transactions, categories, zone)
        val investedAt = { end: LocalDate -> InvestmentHistory.valueAt(end, today, holdings, sales, zone, monthEnd) }
        val now = NetWorthLayers(today, current.wallets, current.savings, current.receivables - current.payables, investedAt(today))
        if (transactions.isEmpty()) return listOf(now)
        val kinds = categories.associate { it.id to it.kind }
        val types = accounts.associate { it.id to it.type }
        val sorted = transactions.sortedByDescending { it.timestamp }
        var layers = now
        var index = 0
        val ends = monthEnds(transactions.minOf { it.date(zone) }, today).let { if (months != null) it.takeLast(months + 1) else it }
        return ends.reversed().map { end ->
            while (index < sorted.size && sorted[index].date(zone) > end) {
                val tx = sorted[index++]
                layers = undo(layers, tx, kinds[tx.categoryId]?.isDebt == true, types)
            }
            layers.copy(end = end, investments = investedAt(end))
        }.reversed()
    }

    fun health(summary: PortfolioSummary, avgMonthlyExpense: Long): FinancialHealth {
        val base = summary.base
        val assets = base.wallets + base.savings + base.receivables + summary.invested
        return FinancialHealth(
            debtRatioPercent = if (assets > 0) base.payables * 100.0 / assets else null,
            emergencyMonths = if (avgMonthlyExpense > 0) (base.wallets + base.savings).toDouble() / avgMonthlyExpense else null,
        )
    }

    private fun undo(layers: NetWorthLayers, tx: Transaction, debt: Boolean, types: Map<Long, AccountType>): NetWorthLayers {
        val debtShift = if (debt) -tx.amount else 0L
        return when (types[tx.walletId]) {
            AccountType.WALLET -> layers.copy(wallets = layers.wallets - tx.amount, debt = layers.debt - debtShift)
            AccountType.SAVING -> layers.copy(savings = layers.savings - tx.amount, debt = layers.debt - debtShift)
            AccountType.DEBT_BOOK -> layers.copy(debt = layers.debt - tx.amount)
            null -> layers
        }
    }

    /** Ngày cuối mỗi tháng từ tháng đầu có dữ liệu; tháng hiện tại kết thúc ở [today]. */
    private fun monthEnds(first: LocalDate, today: LocalDate): List<LocalDate> {
        val ends = mutableListOf<LocalDate>()
        var cursor = first.withDayOfMonth(1)
        while (cursor <= today) {
            ends += cursor.plusMonths(1).minusDays(1).coerceAtMost(today)
            cursor = cursor.plusMonths(1)
        }
        return ends
    }
}
