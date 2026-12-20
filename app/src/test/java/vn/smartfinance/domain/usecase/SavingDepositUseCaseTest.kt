package vn.smartfinance.domain.usecase

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.model.AccountType
import java.time.LocalDate
import java.time.ZoneOffset

class SavingDepositUseCaseTest {
    private val cash = Account(id = 1, profileId = 1, name = "Tiền Mặt", type = AccountType.WALLET)
    private val ledger = FakeLedger(emptyList())
    private val accounts = MemoryAccountRepository(listOf(cash), ledger)
    private val useCase = SavingDepositUseCase(accounts, SaveTransactionUseCase(ledger, ledger))

    private fun request(amount: Long, from: Long?, name: String = "Sổ VCB") =
        NewSaving(profileId = 1, name = name, amount = amount, fromWalletId = from, interestRateBps = 550, termMonths = 6, timestamp = 0)

    @Test fun `mo so tru tien tu vi bang cap chuyen khoan`() = runTest {
        val id = (useCase.open(request(10_000_000, from = 1), ZoneOffset.UTC) as AppResult.Success).data
        val saving = accounts.items.first { it.id == id }
        assertEquals(AccountType.SAVING, saving.type)
        assertEquals(0L, saving.initialBalance)
        assertEquals(550, saving.interestRateBps)
        assertEquals(listOf(-10_000_000L to 1L, 10_000_000L to id), ledger.transactions.map { it.amount to it.walletId })
        assertTrue(ledger.transactions.all { it.excludeFromReport && it.note == "Gửi tiết kiệm: Sổ VCB" })
    }

    @Test fun `mo so khong tru vi thi la so du dau`() = runTest {
        val id = (useCase.open(request(5_000_000, from = null), ZoneOffset.UTC) as AppResult.Success).data
        assertEquals(5_000_000L, accounts.items.first { it.id == id }.initialBalance)
        assertTrue(ledger.transactions.isEmpty())
    }

    @Test fun `ngay gui chon tay quyet dinh ngay giao dich va dao han`() = runTest {
        val sent = LocalDate.of(2026, 1, 15).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val id = (useCase.open(request(1_000_000, from = 1).copy(timestamp = sent), ZoneOffset.UTC) as AppResult.Success).data
        val maturity = LocalDate.of(2026, 7, 15).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        assertEquals(maturity, accounts.items.first { it.id == id }.maturityAt)
        assertTrue(ledger.transactions.all { it.timestamp == sent })
    }

    @Test fun `gui them vao so co san`() = runTest {
        val id = (useCase.open(request(1_000_000, from = 1), ZoneOffset.UTC) as AppResult.Success).data
        val saving = accounts.items.first { it.id == id }
        assertEquals(AppResult.Success(Unit), useCase.deposit(saving, 1, 2_000_000, 10))
        assertEquals(3_000_000L, ledger.transactions.filter { it.walletId == id }.sumOf { it.amount })
        assertValidation(useCase.deposit(cash, 1, 2_000_000, 10))
    }

    @Test fun `tu choi ten trung, thieu tien, vi khong ton tai`() = runTest {
        assertValidation(useCase.open(request(1_000_000, from = 1, name = "tiền mặt"), ZoneOffset.UTC))
        assertValidation(useCase.open(request(0, from = 1), ZoneOffset.UTC))
        assertValidation(useCase.open(request(1_000_000, from = 42), ZoneOffset.UTC))
        assertEquals(1, accounts.items.size)
    }

    private fun assertValidation(result: AppResult<*>) =
        assertTrue("Phải lỗi Validation: $result", (result as? AppResult.Failure)?.error is AppError.Validation)
}
