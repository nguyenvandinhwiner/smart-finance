package vn.smartfinance.domain.finance

import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.domain.model.Transaction
import java.time.LocalDate
import java.time.ZoneId

/** Số dư một ví tại từng mốc cuối tháng của biểu đồ (cùng thứ tự với các mốc). */
data class WalletSeries(val accountId: Long, val name: String, val values: List<Long>)

/**
 * Lịch sử số dư theo từng ví cho biểu đồ tài sản (D72): số dư tại mốc = số dư đầu + Σ giao dịch của ví tới hết ngày đó,
 * cùng công thức với `TransactionDao.observeAccountBalances`, nên điểm cuối khớp số dư hiện tại.
 */
object WalletHistory {

    /** Các tài khoản có thể chọn theo dõi: ví và sổ tiết kiệm chưa lưu trữ (Sổ Nợ không phải "ví"). */
    fun selectable(accounts: List<Account>): List<Account> =
        accounts.filter { !it.archived && it.type != AccountType.DEBT_BOOK }.sortedBy { it.sortOrder }

    fun series(
        selected: List<Account>,
        transactions: List<Transaction>,
        ends: List<LocalDate>,
        zone: ZoneId,
    ): List<WalletSeries> {
        val byWallet = transactions.groupBy { it.walletId }
        return selected.map { account ->
            val txs = byWallet[account.id].orEmpty().map { it.date(zone) to it.amount }.sortedBy { it.first }
            var index = 0
            var balance = account.initialBalance
            val values = ends.map { end ->
                while (index < txs.size && txs[index].first <= end) balance += txs[index++].second
                balance
            }
            WalletSeries(account.id, account.name, values)
        }
    }
}
