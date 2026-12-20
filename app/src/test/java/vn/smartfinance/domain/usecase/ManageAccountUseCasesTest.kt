package vn.smartfinance.domain.usecase

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.domain.model.Transaction

class ManageAccountUseCasesTest {
    private val cash = Account(id = 1, profileId = 1, name = "Tiền Mặt", type = AccountType.WALLET)
    private val bank = Account(id = 2, profileId = 1, name = "VCB", type = AccountType.WALLET)
    private val ledger = FakeLedger(emptyList())
    private val accounts = MemoryAccountRepository(listOf(cash, bank), ledger)
    private val rename = RenameAccountUseCase(accounts)
    private val delete = DeleteAccountUseCase(accounts)

    private fun tx(wallet: Long, amount: Long) = Transaction(profileId = 1, timestamp = 0, amount = amount, walletId = wallet, categoryId = 9)

    @Test fun `doi ten thanh cong va chan trung ten`() = runTest {
        assertEquals(AppResult.Success(Unit), rename(cash, "  Ví tiền mặt "))
        assertEquals("Ví tiền mặt", accounts.items.first { it.id == 1L }.name)
        assertValidation(rename(bank, "ví TIỀN MẶT"))
        assertValidation(rename(bank, "   "))
        assertValidation(rename(bank, "VCB"))
    }

    @Test fun `xoa vi chuyen giao dich sang vi khac`() = runTest {
        ledger.add(tx(2, -50_000)); ledger.add(tx(2, 20_000)); ledger.add(tx(1, -1_000))
        assertEquals(AppResult.Success(Unit), delete(bank, moveToId = 1))
        assertEquals(listOf(1L), accounts.items.map { it.id })
        assertEquals(3, ledger.transactions.count { it.walletId == 1L })
    }

    @Test fun `xoa vi kem giao dich`() = runTest {
        ledger.add(tx(2, -50_000)); ledger.add(tx(1, -1_000))
        assertEquals(AppResult.Success(Unit), delete(bank, moveToId = null))
        assertEquals(listOf(1L), ledger.transactions.map { it.walletId })
    }

    @Test fun `giu lai it nhat mot vi va khong chuyen vao chinh no`() = runTest {
        assertValidation(delete(bank, moveToId = 2))
        assertValidation(delete(bank, moveToId = 99))
        delete(bank, moveToId = null)
        assertValidation(delete(cash, moveToId = null))
        assertEquals(1, accounts.items.size)
    }

    private fun assertValidation(result: AppResult<*>) =
        assertTrue("Phải lỗi Validation: $result", (result as? AppResult.Failure)?.error is AppError.Validation)
}
