package vn.smartfinance.domain.usecase

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import vn.smartfinance.domain.finance.NearbyTransaction
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.finance.AccountBalance
import vn.smartfinance.domain.finance.DebtFlow
import vn.smartfinance.domain.finance.DedupKey
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.Transaction
import vn.smartfinance.domain.repository.CategoryRepository
import vn.smartfinance.domain.repository.TransactionRepository

/** Sổ cái giả trong bộ nhớ cho test use case: lưu giao dịch và danh mục. */
class FakeLedger(initialCategories: List<Category>) : TransactionRepository, CategoryRepository {
    val transactions = mutableListOf<Transaction>()
    private val categories = MutableStateFlow(initialCategories)
    val allCategories: List<Category> get() = categories.value
    private var nextId = 1000L

    override fun observeCategories(profileId: Long, includeHidden: Boolean): Flow<List<Category>> =
        categories.map { list -> list.filter { it.profileId == profileId && (includeHidden || !it.hidden) } }

    override suspend fun save(category: Category): AppResult<Long> {
        val id = if (category.id == 0L) nextId++ else category.id
        categories.value = categories.value.filterNot { it.id == id } + category.copy(id = id)
        return AppResult.Success(id)
    }

    override suspend fun setHidden(profileId: Long, categoryId: Long, hidden: Boolean): AppResult<Unit> {
        categories.value = categories.value.map { if (it.id == categoryId) it.copy(hidden = hidden) else it }
        return AppResult.Success(Unit)
    }

    override suspend fun add(transaction: Transaction): AppResult<Long> {
        val hash = transaction.dedupHash
        if (hash != null && transactions.any { it.profileId == transaction.profileId && it.dedupHash == hash }) {
            return AppResult.Failure(AppError.Duplicate) // như index unique (profileId, dedupHash) của Room
        }
        val id = nextId++
        transactions += transaction.copy(id = id)
        return AppResult.Success(id)
    }

    override suspend fun addAll(transactions: List<Transaction>): AppResult<List<Long>> =
        AppResult.Success(transactions.map { (add(it) as AppResult.Success).data })

    override suspend fun update(transaction: Transaction): AppResult<Unit> {
        val index = transactions.indexOfFirst { it.id == transaction.id && it.profileId == transaction.profileId }
        if (index < 0) return AppResult.Failure(AppError.NotFound)
        transactions[index] = transaction
        return AppResult.Success(Unit)
    }

    override suspend fun get(profileId: Long, transactionId: Long): AppResult<Transaction> =
        transactions.firstOrNull { it.id == transactionId }?.let { AppResult.Success(it) } ?: AppResult.Failure(AppError.NotFound)

    override suspend fun delete(profileId: Long, transactionId: Long): AppResult<Unit> =
        if (transactions.removeAll { it.id == transactionId }) AppResult.Success(Unit) else AppResult.Failure(AppError.NotFound)

    override suspend fun deleteAll(profileId: Long, transactionIds: List<Long>): AppResult<Int> {
        val before = transactions.size
        transactions.removeAll { it.profileId == profileId && it.id in transactionIds }
        return AppResult.Success(before - transactions.size)
    }

    override suspend fun recategorize(profileId: Long, transactionIds: List<Long>, categoryId: Long): AppResult<Int> {
        var changed = 0
        transactions.replaceAll { tx ->
            if (tx.profileId == profileId && tx.id in transactionIds) tx.copy(categoryId = categoryId).also { changed++ } else tx
        }
        return AppResult.Success(changed)
    }

    override suspend fun dedupKeysBetween(profileId: Long, from: Long, to: Long): AppResult<List<DedupKey>> =
        AppResult.Success(
            transactions.filter { it.profileId == profileId && it.timestamp in from..to }
                .map { DedupKey(it.timestamp, it.amount, it.walletId) },
        )

    override fun observeStamp(profileId: Long): Flow<vn.smartfinance.domain.finance.TransactionStamp> = emptyFlow()

    override suspend fun nearbyForDedup(profileId: Long, from: Long, to: Long): AppResult<List<NearbyTransaction>> =
        AppResult.Success(
            transactions.filter { it.profileId == profileId && it.timestamp in from..to }
                .map { NearbyTransaction(DedupKey(it.timestamp, it.amount, it.walletId), it.note, it.source) },
        )

    override fun observeTransactions(profileId: Long, from: Long, to: Long): Flow<List<Transaction>> = emptyFlow()
    override fun observePendingNotes(profileId: Long): Flow<List<Transaction>> = emptyFlow()
    override fun observeAccountBalances(profileId: Long): Flow<List<AccountBalance>> = emptyFlow()
    override fun observeDebtFlows(profileId: Long): Flow<List<DebtFlow>> = emptyFlow()
    override fun observeDebtTransactions(profileId: Long): Flow<List<Transaction>> = emptyFlow()
}
