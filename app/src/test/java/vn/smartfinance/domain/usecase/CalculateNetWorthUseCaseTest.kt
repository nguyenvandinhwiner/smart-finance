package vn.smartfinance.domain.usecase

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.finance.AccountBalance
import vn.smartfinance.domain.finance.DebtFlow
import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.Transaction
import vn.smartfinance.domain.repository.TransactionRepository

class CalculateNetWorthUseCaseTest {

    private val balances = MutableStateFlow(listOf(AccountBalance(1, AccountType.WALLET, 10_000_000)))
    private val debts = MutableStateFlow(emptyList<DebtFlow>())
    private val useCase = CalculateNetWorthUseCase(FakeTransactionRepository(balances, debts))

    @Test
    fun `phat lai gia tri moi khi giao dich no thay doi`() = runTest {
        assertEquals(10_000_000L, useCase(1).first().total)

        debts.value = listOf(DebtFlow("A", CategoryKind.BORROW, AccountType.WALLET, 4_000_000))
        balances.value = listOf(AccountBalance(1, AccountType.WALLET, 14_000_000))

        val updated = useCase(1).first()
        assertEquals(14_000_000L, updated.wallets)
        assertEquals(4_000_000L, updated.payables)
        assertEquals("Đi vay không làm thay đổi tài sản ròng", 10_000_000L, updated.total)
    }

    private class FakeTransactionRepository(
        private val balances: Flow<List<AccountBalance>>,
        private val debts: Flow<List<DebtFlow>>,
    ) : TransactionRepository {
        override fun observeAccountBalances(profileId: Long) = balances
        override fun observeDebtFlows(profileId: Long) = debts
        override fun observeTransactions(profileId: Long, from: Long, to: Long): Flow<List<Transaction>> = emptyFlow()
        override fun observePendingNotes(profileId: Long): Flow<List<Transaction>> = emptyFlow()
        override fun observeDebtTransactions(profileId: Long): Flow<List<Transaction>> = emptyFlow()
        override suspend fun get(profileId: Long, transactionId: Long): AppResult<Transaction> =
            AppResult.Failure(vn.smartfinance.core.common.AppError.NotFound)
        override suspend fun dedupKeysBetween(profileId: Long, from: Long, to: Long) =
            AppResult.Success(emptyList<vn.smartfinance.domain.finance.DedupKey>())
        override fun observeStamp(profileId: Long) = emptyFlow<vn.smartfinance.domain.finance.TransactionStamp>()
        override suspend fun nearbyForDedup(profileId: Long, from: Long, to: Long) =
            AppResult.Success(emptyList<vn.smartfinance.domain.finance.NearbyTransaction>())
        override suspend fun addAll(transactions: List<Transaction>): AppResult<List<Long>> = AppResult.Success(emptyList())
        override suspend fun add(transaction: Transaction): AppResult<Long> = AppResult.Success(1)
        override suspend fun update(transaction: Transaction): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun delete(profileId: Long, transactionId: Long): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun deleteAll(profileId: Long, transactionIds: List<Long>): AppResult<Int> = AppResult.Success(0)
        override suspend fun recategorize(profileId: Long, transactionIds: List<Long>, categoryId: Long): AppResult<Int> = AppResult.Success(0)
    }
}
