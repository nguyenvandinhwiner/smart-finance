package vn.smartfinance.domain.usecase

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.CategoryKind
import java.time.LocalDate
import java.time.ZoneOffset

class SettleSavingUseCaseTest {
    private val zone = ZoneOffset.UTC
    private val now = LocalDate.of(2026, 12, 18).atStartOfDay(zone).toInstant().toEpochMilli()
    private val ledger = FakeLedger(listOf(Category(id = 40, profileId = 1, name = "Lãi Suất", kind = CategoryKind.INCOME, color = "#0", icon = "x")))
    private val saving = Account(id = 7, profileId = 1, name = "Sổ VCB", type = AccountType.SAVING, interestRateBps = 600, termMonths = 6, maturityAt = 1)
    private val accounts = MemoryAccountRepository(listOf(saving, Account(id = 3, profileId = 1, name = "VCB", type = AccountType.WALLET)))
    private val settle = SettleSavingUseCase(SaveTransactionUseCase(ledger, ledger), accounts, ledger)

    private fun request(renewal: SavingRenewal?, interest: Long = 3_000_000, wallet: Long? = 3) =
        SavingSettlement(saving, 100_000_000, interest, now, renewal, wallet)

    @Test fun `tai tuc nhap lai vao goc va cap nhat lai suat ky han moi`() = runTest {
        assertTrue(settle(request(SavingRenewal(rateBps = 550, termMonths = 3, interestToWallet = false), wallet = null), zone) is AppResult.Success)
        val income = ledger.transactions.single()
        assertEquals(Triple(3_000_000L, 7L, 40L), Triple(income.amount, income.walletId, income.categoryId))
        assertFalse(income.excludeFromReport)
        val renewed = accounts.items.single { it.id == 7L }
        assertEquals(550 to 3, renewed.interestRateBps to renewed.termMonths)
        assertEquals(LocalDate.of(2027, 3, 18).atStartOfDay(zone).toInstant().toEpochMilli(), renewed.maturityAt)
        assertFalse(renewed.archived)
    }

    @Test fun `tai tuc rut lai ve vi`() = runTest {
        settle(request(SavingRenewal(rateBps = 600, termMonths = 6, interestToWallet = true)), zone)
        assertEquals(listOf(3_000_000L to 7L, -3_000_000L to 7L, 3_000_000L to 3L), ledger.transactions.map { it.amount to it.walletId })
    }

    @Test fun `rut het chuyen goc cong lai ve vi va luu tru so`() = runTest {
        settle(request(renewal = null), zone)
        assertEquals(listOf(3_000_000L, -103_000_000L, 103_000_000L), ledger.transactions.map { it.amount })
        assertTrue(accounts.items.single { it.id == 7L }.archived)
    }

    @Test fun `khong co lai thi khong ghi khoan thu, tao danh muc khi thieu`() = runTest {
        settle(request(renewal = null, interest = 0), zone)
        assertEquals(2, ledger.transactions.size)
        val bare = FakeLedger(emptyList())
        SettleSavingUseCase(SaveTransactionUseCase(bare, bare), accounts, bare)(request(SavingRenewal(null, 1, false), wallet = null), zone)
        assertEquals(CategoryKind.INCOME, bare.allCategories.single { it.name == SettleSavingUseCase.INTEREST_NAME }.kind)
    }

    @Test fun `tu choi thieu vi nhan, ky han sai, khong phai so`() = runTest {
        fun bad(r: AppResult<Unit>) = assertTrue(r is AppResult.Failure && r.error is AppError.Validation)
        bad(settle(request(renewal = null, wallet = null), zone))
        bad(settle(request(SavingRenewal(600, 0, false)), zone))
        bad(settle(request(SavingRenewal(600, 6, true), wallet = 7), zone))
        bad(settle(request(null).copy(saving = saving.copy(type = AccountType.WALLET)), zone))
        assertTrue(ledger.transactions.isEmpty())
    }
}
