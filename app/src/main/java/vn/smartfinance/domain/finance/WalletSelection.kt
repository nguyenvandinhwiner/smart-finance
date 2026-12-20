package vn.smartfinance.domain.finance

import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.model.AccountType

/** Ô "Ví" ở Tổng quan: hiện tổng mọi ví hoặc một ví người dùng chọn. */
object WalletSelection {

    /** Ví thường chưa lưu trữ, theo thứ tự sắp xếp — các lựa chọn của ô Ví. */
    fun choices(accounts: Collection<Account>): List<Account> =
        accounts.filter { it.type == AccountType.WALLET && !it.archived }.sortedBy { it.sortOrder }

    /** Ví đã chọn nếu còn hợp lệ; ví bị xoá/lưu trữ hoặc chưa chọn ⇒ null (= tất cả ví). */
    fun resolve(selectedId: Long?, accounts: Collection<Account>): Account? =
        selectedId?.let { id -> choices(accounts).firstOrNull { it.id == id } }

    /** Số dư hiển thị: tổng các ví ([allWallets], cùng số với Tài sản ròng) hoặc số dư của ví đã chọn. */
    fun amount(selected: Account?, balances: List<AccountBalance>, allWallets: Long): Long =
        selected?.let { account -> balances.firstOrNull { it.accountId == account.id }?.balance ?: 0L } ?: allWallets
}
