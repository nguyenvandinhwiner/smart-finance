package vn.smartfinance.domain.usecase

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.domain.repository.AccountRepository

class WithdrawSavingUseCaseTest {

    private val ledger = FakeLedger(emptyList())
    private val accounts = RecordingAccounts()
    private val withdraw = WithdrawSavingUseCase(SaveTransactionUseCase(ledger, ledger), accounts, ledger)
    private val saving = Account(id = 7, profileId = 1, name = "Sổ VCB", type = AccountType.SAVING)

    @Test
    fun `rut mot phan tao cap chuyen khoan va giu so`() = runTest {
        val result = withdraw(request(amount = 2_000_000, archive = true))
        assertTrue(result is AppResult.Success)
        val (out, into) = ledger.transactions
        assertEquals(-2_000_000L to 7L, out.amount to out.walletId)
        assertEquals(2_000_000L to 3L, into.amount to into.walletId)
        assertTrue(ledger.transactions.all { it.excludeFromReport && it.note == "Rút tiết kiệm: Sổ VCB" })
        assertTrue(accounts.archived.isEmpty())
    }

    @Test
    fun `rut toan bo lay het so du va luu tru so khi duoc chon`() = runTest {
        withdraw(request(amount = null, archive = true))
        assertEquals(listOf(-5_000_000L, 5_000_000L), ledger.transactions.map { it.amount })
        assertEquals("Rút toàn bộ tiết kiệm: Sổ VCB", ledger.transactions.first().note)
        assertEquals(listOf(7L), accounts.archived)
    }

    @Test
    fun `nhap dung bang so du cung la rut toan bo nhung khong luu tru neu bo chon`() = runTest {
        withdraw(request(amount = 5_000_000, archive = false))
        assertEquals("Rút toàn bộ tiết kiệm: Sổ VCB", ledger.transactions.first().note)
        assertTrue(accounts.archived.isEmpty())
    }

    @Test
    fun `rut truoc han co lai ghi thu Lai Suat vao so roi chuyen goc cong lai ve vi`() = runTest {
        withdraw(request(amount = 2_000_000).copy(interest = 37_808))
        val income = ledger.transactions.single { !it.excludeFromReport }
        assertEquals(37_808L to 7L, income.amount to income.walletId)
        val into = ledger.transactions.single { it.walletId == 3L }
        assertEquals(2_037_808L, into.amount)
        assertEquals(0L, ledger.transactions.filter { it.walletId == 7L }.sumOf { it.amount } + 2_000_000L)
    }

    @Test
    fun `tu choi so tien vuot so du, bang 0, so rong hoac khong phai tiet kiem`() = runTest {
        assertValidation(withdraw(request(amount = 5_000_001)))
        assertValidation(withdraw(request(amount = 0)))
        assertValidation(withdraw(request(amount = null, balance = 0)))
        assertValidation(withdraw(request(amount = 1).copy(saving = saving.copy(type = AccountType.WALLET))))
        assertValidation(withdraw(request(amount = 1).copy(toWalletId = 7)))
        assertTrue(ledger.transactions.isEmpty())
        assertTrue(accounts.archived.isEmpty())
    }

    private fun request(amount: Long?, balance: Long = 5_000_000, archive: Boolean = false) =
        SavingWithdrawal(saving, balance, toWalletId = 3, amount = amount, timestamp = 1_000L, archiveWhenEmpty = archive)

    private fun assertValidation(result: AppResult<Unit>) {
        assertTrue(result is AppResult.Failure && result.error is AppError.Validation)
    }

    private class RecordingAccounts : AccountRepository {
        val archived = mutableListOf<Long>()
        override fun observeAccounts(profileId: Long): Flow<List<Account>> = emptyFlow()
        override suspend fun save(account: Account): AppResult<Long> = AppResult.Success(account.id)
        override suspend fun countTransactions(profileId: Long, accountId: Long) = AppResult.Success(0)
        override suspend fun delete(profileId: Long, accountId: Long, moveToId: Long?) = AppResult.Success(Unit)
        override suspend fun setArchived(profileId: Long, accountId: Long, archived: Boolean): AppResult<Unit> {
            if (archived) this.archived += accountId
            return AppResult.Success(Unit)
        }
    }
}
