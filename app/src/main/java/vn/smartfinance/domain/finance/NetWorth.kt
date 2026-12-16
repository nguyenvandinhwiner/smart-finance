package vn.smartfinance.domain.finance

import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.domain.model.CategoryKind

/** Số dư hiện tại của một tài khoản = số dư đầu + tổng giao dịch. */
data class AccountBalance(val accountId: Long, val type: AccountType, val balance: Long)

/** Tổng tiền của các giao dịch nợ, gom theo người + loại danh mục + loại tài khoản. */
data class DebtFlow(
    val personName: String?,
    val kind: CategoryKind,
    val accountType: AccountType,
    val amount: Long,
)

data class NetWorth(
    val wallets: Long,
    val savings: Long,
    /** Tiền người khác đang nợ mình (Cho Vay chưa thu). */
    val receivables: Long,
    /** Tiền mình đang nợ người khác (Đi Vay chưa trả). */
    val payables: Long,
) {
    /** Tổng Tài Sản Ròng = Ví + Tiết Kiệm + Cho Vay − Nợ. */
    val total: Long get() = wallets + savings + receivables - payables
}
