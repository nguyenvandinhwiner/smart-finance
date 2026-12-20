package vn.smartfinance.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import vn.smartfinance.domain.finance.NearbyTransaction
import vn.smartfinance.domain.finance.TransactionStamp
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.data.local.dao.AccountDao
import vn.smartfinance.data.local.dao.CategoryDao
import vn.smartfinance.data.local.dao.TransactionDao
import vn.smartfinance.data.local.dbCall
import vn.smartfinance.data.local.toDomain
import vn.smartfinance.data.local.toEntity
import vn.smartfinance.data.local.toUnitResult
import vn.smartfinance.domain.finance.AccountBalance
import vn.smartfinance.domain.finance.DebtFlow
import vn.smartfinance.domain.finance.DedupKey
import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.Transaction
import vn.smartfinance.domain.model.TransactionStatus
import vn.smartfinance.domain.repository.AccountRepository
import vn.smartfinance.domain.repository.CategoryRepository
import vn.smartfinance.domain.repository.TransactionRepository
import javax.inject.Inject

class AccountRepositoryImpl @Inject constructor(private val dao: AccountDao) : AccountRepository {

    override fun observeAccounts(profileId: Long): Flow<List<Account>> =
        dao.observeByProfile(profileId).map { list -> list.map { it.toDomain() } }

    override suspend fun save(account: Account): AppResult<Long> = dbCall {
        val entity = account.toEntity()
        if (entity.id == 0L) dao.insert(entity) else entity.id.also { dao.update(entity) }
    }

    override suspend fun setArchived(profileId: Long, accountId: Long, archived: Boolean) =
        dbCall { dao.setArchived(profileId, accountId, archived) }.toUnitResult()

    override suspend fun countTransactions(profileId: Long, accountId: Long): AppResult<Int> =
        dbCall { dao.countTransactions(profileId, accountId) }

    override suspend fun delete(profileId: Long, accountId: Long, moveToId: Long?): AppResult<Unit> =
        dbCall { dao.deleteAccount(profileId, accountId, moveToId) }.toUnitResult()
}

class CategoryRepositoryImpl @Inject constructor(private val dao: CategoryDao) : CategoryRepository {

    override fun observeCategories(profileId: Long, includeHidden: Boolean): Flow<List<Category>> =
        dao.observeByProfile(profileId, includeHidden).map { list -> list.map { it.toDomain() } }

    override suspend fun save(category: Category): AppResult<Long> = dbCall {
        val entity = category.toEntity()
        if (entity.id == 0L) dao.insert(entity) else entity.id.also { dao.update(entity) }
    }

    override suspend fun setHidden(profileId: Long, categoryId: Long, hidden: Boolean) =
        dbCall { dao.setHidden(profileId, categoryId, hidden) }.toUnitResult()
}

class TransactionRepositoryImpl @Inject constructor(private val dao: TransactionDao) : TransactionRepository {

    override fun observeTransactions(profileId: Long, from: Long, to: Long): Flow<List<Transaction>> =
        dao.observeRange(profileId, from, to).map { list -> list.map { it.toDomain() } }

    override fun observePendingNotes(profileId: Long): Flow<List<Transaction>> =
        dao.observeByStatus(profileId, TransactionStatus.PENDING_NOTE).map { list -> list.map { it.toDomain() } }

    override fun observeAccountBalances(profileId: Long): Flow<List<AccountBalance>> =
        dao.observeAccountBalances(profileId)

    override fun observeDebtFlows(profileId: Long): Flow<List<DebtFlow>> = dao.observeDebtFlows(profileId)

    override fun observeDebtTransactions(profileId: Long): Flow<List<Transaction>> =
        dao.observeDebtTransactions(profileId).map { list -> list.map { it.toDomain() } }

    override suspend fun get(profileId: Long, transactionId: Long): AppResult<Transaction> =
        when (val result = dbCall { dao.getById(profileId, transactionId) }) {
            is AppResult.Success -> result.data?.let { AppResult.Success(it.toDomain()) } ?: AppResult.Failure(AppError.NotFound)
            is AppResult.Failure -> result
        }

    override suspend fun dedupKeysBetween(profileId: Long, from: Long, to: Long): AppResult<List<DedupKey>> =
        dbCall { dao.dedupKeysBetween(profileId, from, to) }

    override fun observeStamp(profileId: Long): Flow<TransactionStamp> = dao.observeStamp(profileId)

    override suspend fun nearbyForDedup(profileId: Long, from: Long, to: Long): AppResult<List<NearbyTransaction>> = dbCall {
        dao.nearbyForDedup(profileId, from, to).map { NearbyTransaction(DedupKey(it.timestamp, it.amount, it.walletId), it.note, it.source) }
    }

    override suspend fun add(transaction: Transaction): AppResult<Long> = dbCall {
        val now = System.currentTimeMillis()
        dao.insert(transaction.copy(id = 0).toEntity(createdAt = now, updatedAt = now))
    }

    override suspend fun addAll(transactions: List<Transaction>): AppResult<List<Long>> = dbCall {
        val now = System.currentTimeMillis()
        dao.insertAll(transactions.map { it.copy(id = 0).toEntity(createdAt = now, updatedAt = now) })
    }

    /** Giữ nguyên createdAt; trả NotFound nếu giao dịch không thuộc hồ sơ. */
    override suspend fun update(transaction: Transaction): AppResult<Unit> = dbCall {
        val createdAt = dao.createdAt(transaction.profileId, transaction.id) ?: return@dbCall 0
        dao.update(transaction.toEntity(createdAt = createdAt, updatedAt = System.currentTimeMillis()))
    }.toUnitResult()

    override suspend fun delete(profileId: Long, transactionId: Long): AppResult<Unit> =
        dbCall { dao.delete(profileId, transactionId) }.toUnitResult()

    override suspend fun deleteAll(profileId: Long, transactionIds: List<Long>): AppResult<Int> =
        if (transactionIds.isEmpty()) AppResult.Success(0) else dbCall { dao.deleteAll(profileId, transactionIds) }

    override suspend fun recategorize(profileId: Long, transactionIds: List<Long>, categoryId: Long): AppResult<Int> =
        if (transactionIds.isEmpty()) AppResult.Success(0) else dbCall { dao.recategorize(profileId, transactionIds, categoryId) }
}
