package vn.smartfinance.domain.finance

import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.Transaction
import java.time.LocalDate
import java.time.ZoneId

/** Tài sản ròng thay đổi từ đầu tháng: [delta] đồng, [percent] so với đầu tháng (null khi đầu tháng ≤ 0). */
data class NetWorthChange(val delta: Long, val percent: Double?)

/** Một lát của biểu đồ chi tiêu tháng; [category] null = gộp "Khác". */
data class SpendingSlice(val category: Category?, val amount: Long, val percent: Double)

/** Số liệu phần đầu màn Tổng quan (mẫu `giao dien/`): lời chào, % tài sản tháng này, biểu đồ chi tiêu. */
object HomeDashboard {
    const val TOP_SLICES = 3

    /** "Chào buổi sáng" 4–10h, "trưa" 11–12h, "chiều" 13–17h, còn lại "tối". */
    fun greeting(hour: Int): String = when (hour) {
        in 4..10 -> "Chào buổi sáng"
        in 11..12 -> "Chào buổi trưa"
        in 13..17 -> "Chào buổi chiều"
        else -> "Chào buổi tối"
    }

    /**
     * Thay đổi tài sản ròng trong tháng = Σ ảnh hưởng của giao dịch tháng này, cùng quy ước với
     * [TrendCalculator.netWorthHistory]: giao dịch nợ ở ví thật không đổi tài sản ròng nên bỏ qua.
     * [current] gồm đầu tư thì truyền [investmentDelta] = đầu tư hiện tại − đầu tư cuối tháng trước
     * ([monthInvestmentDelta]); tiền mua/bán ở ví đã nằm trong giao dịch tháng.
     */
    fun monthChange(
        current: Long,
        monthTransactions: List<Transaction>,
        categories: List<Category>,
        accounts: List<Account>,
        investmentDelta: Long = 0,
    ): NetWorthChange {
        val kinds = categories.associate { it.id to it.kind }
        val types = accounts.associate { it.id to it.type }
        val delta = investmentDelta + monthTransactions.sumOf { tx ->
            if (kinds[tx.categoryId]?.isDebt == true && types[tx.walletId] != AccountType.DEBT_BOOK) 0L else tx.amount
        }
        val start = current - delta
        return NetWorthChange(delta, if (start > 0) delta * 100.0 / start else null)
    }

    /** Đầu tư hôm nay − đầu tư cuối tháng trước (số chốt nếu có), cùng quy ước [InvestmentHistory]. */
    fun monthInvestmentDelta(summary: PortfolioSummary, transactions: List<Transaction>, categories: List<Category>, today: LocalDate, zone: ZoneId): Long {
        val sales = InvestmentHistory.sales(transactions, categories, zone)
        val previousEnd = today.withDayOfMonth(1).minusDays(1)
        return summary.invested - InvestmentHistory.valueAt(previousEnd, today, summary.holdings, sales, zone, summary.monthEndValues)
    }

    /** [TOP_SLICES] nhóm chi lớn nhất, phần còn lại gộp thành một lát "Khác" (nếu có). */
    fun spendingSlices(shares: List<CategoryShare>, top: Int = TOP_SLICES): List<SpendingSlice> {
        val total = shares.sumOf { it.amount }.takeIf { it > 0 } ?: return emptyList()
        val head = shares.take(top).map { SpendingSlice(it.category, it.amount, it.amount * 100.0 / total) }
        val rest = shares.drop(top).sumOf { it.amount }
        return if (rest > 0) head + SpendingSlice(null, rest, rest * 100.0 / total) else head
    }

    /**
     * Khoản chi trong tháng tạo nên [slice], mới nhất trước: nhóm cha khớp danh mục của lát (con tính vào cha);
     * lát "Khác" (category null) = các nhóm không có lát riêng trong [slices].
     */
    fun sliceTransactions(monthTransactions: List<Transaction>, categories: List<Category>, slice: SpendingSlice, slices: List<SpendingSlice>): List<Transaction> {
        val flow = FlowClassifier(categories)
        val byId = categories.associateBy { it.id }
        val groupOf = { tx: Transaction -> byId[tx.categoryId]?.parentId?.takeIf(byId::containsKey) ?: tx.categoryId }
        val shown = slices.mapNotNull { it.category?.id }.toSet()
        val target = slice.category?.id
        return monthTransactions.filter { flow.expense(it) > 0 }
            .filter { tx -> groupOf(tx).let { if (target != null) it == target else it !in shown } }
            .sortedByDescending { it.timestamp }
    }
}
