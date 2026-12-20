package vn.smartfinance.domain.usecase

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.repository.AccountRepository

/** Kho tài khoản giả trong bộ nhớ; [ledger] (nếu có) để đếm/chuyển/xoá giao dịch khi xoá ví. */
class MemoryAccountRepository(initial: List<Account>, private val ledger: FakeLedger? = null) : AccountRepository {
    private val flow = MutableStateFlow(initial)
    val items: List<Account> get() = flow.value
    private var nextId = 500L

    override fun observeAccounts(profileId: Long): Flow<List<Account>> = flow.map { list -> list.filter { it.profileId == profileId } }

    override suspend fun save(account: Account): AppResult<Long> {
        val id = if (account.id == 0L) nextId++ else account.id
        if (flow.value.any { it.id != id && it.profileId == account.profileId && it.name == account.name }) return AppResult.Failure(AppError.Duplicate)
        flow.value = flow.value.filterNot { it.id == id } + account.copy(id = id)
        return AppResult.Success(id)
    }

    override suspend fun setArchived(profileId: Long, accountId: Long, archived: Boolean): AppResult<Unit> {
        flow.value = flow.value.map { if (it.id == accountId) it.copy(archived = archived) else it }
        return AppResult.Success(Unit)
    }

    override suspend fun countTransactions(profileId: Long, accountId: Long): AppResult<Int> =
        AppResult.Success(ledger?.transactions?.count { it.walletId == accountId } ?: 0)

    override suspend fun delete(profileId: Long, accountId: Long, moveToId: Long?): AppResult<Unit> {
        ledger?.transactions?.let { list ->
            if (moveToId != null) list.replaceAll { if (it.walletId == accountId) it.copy(walletId = moveToId) else it }
            else list.removeAll { it.walletId == accountId }
        }
        flow.value = flow.value.filterNot { it.id == accountId }
        return AppResult.Success(Unit)
    }
}
