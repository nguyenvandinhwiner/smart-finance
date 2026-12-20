package vn.smartfinance.domain.usecase

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.finance.DebtEntry
import vn.smartfinance.domain.finance.DebtLoan
import vn.smartfinance.domain.finance.PersonDebt
import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.Transaction
import vn.smartfinance.domain.repository.AccountRepository

class AdjustBalanceUseCaseTest {

    private val debtCategories = listOf(
        CategoryKind.LEND, CategoryKind.COLLECT_DEBT, CategoryKind.BORROW, CategoryKind.REPAY_DEBT,
    ).mapIndexed { i, kind -> Category(id = 10L + i, profileId = 1, name = kind.name, kind = kind, color = "#000000", icon = "x") }
    private val ledger = FakeLedger(debtCategories)
    private val accounts = MemoryAccounts()
    private val adjust = AdjustBalanceUseCase(ledger, ledger, accounts)
    private val wallet = Account(id = 3, profileId = 1, name = "Tiền Mặt", type = AccountType.WALLET)

    @Test fun `hieu chinh vi ghi giao dich chenh lech loai khoi bao cao`() = runTest {
        val result = adjust.account(wallet, current = 1_200_000, target = 1_000_000, timestamp = 5)
        assertEquals(-200_000L, (result as AppResult.Success).data)
        val tx = ledger.transactions.single()
        assertEquals(Triple(-200_000L, 3L, true), Triple(tx.amount, tx.walletId, tx.excludeFromReport))
        val category = ledger.allCategories.single { it.id == tx.categoryId }
        assertEquals(CategoryKind.ADJUSTMENT to "Điều Chỉnh Số Dư", category.kind to category.name)
        // Lần sau dùng lại danh mục đã tạo.
        adjust.account(wallet, current = 1_000_000, target = 1_500_000, timestamp = 6)
        assertEquals(1, ledger.allCategories.count { it.kind == CategoryKind.ADJUSTMENT })
    }

    @Test fun `tu choi so du khong doi va tai khoan so no`() = runTest {
        assertValidation(adjust.account(wallet, 500, 500, 1))
        assertValidation(adjust.account(wallet.copy(type = AccountType.DEBT_BOOK), 0, 5, 1))
        assertTrue(ledger.transactions.isEmpty())
    }

    @Test fun `hieu chinh no ghi vao so no, tao so no neu chua co, noi vao khoan dang mo`() = runTest {
        val person = person(outstanding = 3_000_000, code = "L1")
        val result = adjust.person(1, person, target = 2_000_000, timestamp = 9)
        assertEquals(-1_000_000L, (result as AppResult.Success).data)
        val tx = ledger.transactions.single()
        val book = accounts.saved.single()
        assertEquals(AccountType.DEBT_BOOK, book.type)
        assertEquals(book.id, tx.walletId)
        assertEquals(CategoryKind.COLLECT_DEBT, debtCategories.single { it.id == tx.categoryId }.kind)
        assertEquals(Triple("L1", "Anh Toàn", -1_000_000L), Triple(tx.linkedTransactionCode, tx.personName, tx.amount))
    }

    @Test fun `chon loai giao dich theo chieu no`() {
        assertEquals(CategoryKind.LEND, BalanceAdjustment.debtKind(100, 300))
        assertEquals(CategoryKind.COLLECT_DEBT, BalanceAdjustment.debtKind(300, 0))
        assertEquals(CategoryKind.BORROW, BalanceAdjustment.debtKind(-100, -400))
        assertEquals(CategoryKind.REPAY_DEBT, BalanceAdjustment.debtKind(-400, 0))
        assertEquals(CategoryKind.BORROW, BalanceAdjustment.debtKind(0, -50))
    }

    private fun person(outstanding: Long, code: String): PersonDebt {
        val tx = Transaction(profileId = 1, timestamp = 1, amount = -outstanding, walletId = 3, categoryId = 10, personName = "Anh Toàn", linkedTransactionCode = code)
        return PersonDebt("anh toàn", "Anh Toàn", listOf(DebtLoan(code, listOf(DebtEntry(tx, CategoryKind.LEND, outstanding)))))
    }

    private fun assertValidation(result: AppResult<Long>) {
        assertTrue(result is AppResult.Failure && result.error is AppError.Validation)
    }

    private class MemoryAccounts : AccountRepository {
        val saved = mutableListOf<Account>()
        private val flow = MutableStateFlow<List<Account>>(emptyList())
        override fun observeAccounts(profileId: Long): Flow<List<Account>> = flow
        override suspend fun save(account: Account): AppResult<Long> {
            val stored = account.copy(id = 500L + saved.size)
            saved += stored
            flow.value = saved.toList()
            return AppResult.Success(stored.id)
        }
        override suspend fun countTransactions(profileId: Long, accountId: Long) = AppResult.Success(0)
        override suspend fun delete(profileId: Long, accountId: Long, moveToId: Long?) = AppResult.Success(Unit)
        override suspend fun setArchived(profileId: Long, accountId: Long, archived: Boolean) = AppResult.Success(Unit)
    }
}
