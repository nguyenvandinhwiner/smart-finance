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

class UpdateSavingTermsUseCaseTest {
    private val zone = ZoneOffset.UTC
    private fun ms(d: LocalDate) = d.atStartOfDay(zone).toInstant().toEpochMilli()
    private val now = ms(LocalDate.of(2026, 12, 18))
    private val saving = Account(
        id = 3, profileId = 1, name = "Sổ VCB", type = AccountType.SAVING,
        interestRateBps = 500, termMonths = 6, maturityAt = ms(LocalDate.of(2027, 3, 1)),
    )
    private val cash = Account(id = 1, profileId = 1, name = "Tiền Mặt", type = AccountType.WALLET)
    private val accounts = MemoryAccountRepository(listOf(cash, saving))
    private val update = UpdateSavingTermsUseCase(accounts)

    @Test fun `sua lai suat, ky han va tinh lai ngay dao han tu ngay gui`() = runTest {
        val start = ms(LocalDate.of(2026, 10, 15))
        assertEquals(AppResult.Success(Unit), update(saving, SavingTerms(650, 12, start), now, zone))
        val saved = accounts.items.first { it.id == 3L }
        assertEquals(650, saved.interestRateBps)
        assertEquals(12, saved.termMonths)
        assertEquals(ms(LocalDate.of(2027, 10, 15)), saved.maturityAt)
    }

    @Test fun `bo ky han thi khong con ngay dao han`() = runTest {
        assertEquals(AppResult.Success(Unit), update(saving, SavingTerms(300, null, now), now, zone))
        assertEquals(null, accounts.items.first { it.id == 3L }.maturityAt)
    }

    @Test fun `ngay gui hien tai = dao han tru ky han`() {
        assertEquals(ms(LocalDate.of(2026, 9, 1)), UpdateSavingTermsUseCase.currentStart(saving, zone, fallback = now))
        assertEquals(now, UpdateSavingTermsUseCase.currentStart(saving.copy(maturityAt = null), zone, fallback = now))
    }

    @Test fun `tu choi vi thuong, lai suat am, ky han 0, ngay gui tuong lai`() = runTest {
        assertValidation(update(cash, SavingTerms(500, 6, now), now, zone))
        assertValidation(update(saving, SavingTerms(-1, 6, now), now, zone))
        assertValidation(update(saving, SavingTerms(500, 0, now), now, zone))
        assertValidation(update(saving, SavingTerms(500, 6, now + 86_400_000), now, zone))
        assertEquals(500, accounts.items.first { it.id == 3L }.interestRateBps)
    }

    private fun assertValidation(result: AppResult<*>) =
        assertTrue("Phải lỗi Validation: $result", (result as? AppResult.Failure)?.error is AppError.Validation)
}
