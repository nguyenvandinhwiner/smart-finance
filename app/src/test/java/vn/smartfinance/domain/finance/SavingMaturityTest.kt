package vn.smartfinance.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.model.AccountType
import java.time.LocalDate
import java.time.ZoneOffset

class SavingMaturityTest {
    private val zone = ZoneOffset.UTC
    private fun ms(d: LocalDate) = d.atStartOfDay(zone).toInstant().toEpochMilli()
    private val maturity = LocalDate.of(2026, 12, 1)
    private val saving = Account(
        id = 1, profileId = 1, name = "Sổ VCB", type = AccountType.SAVING,
        interestRateBps = 600, termMonths = 6, maturityAt = ms(maturity),
    )

    @Test fun `nhan biet so den han, bo so luu tru, vi thuong, so chua den han`() {
        val now = ms(LocalDate.of(2026, 12, 18))
        assertTrue(SavingMaturity.isMatured(saving, now))
        assertFalse(SavingMaturity.isMatured(saving, ms(maturity) - 1))
        assertFalse(SavingMaturity.isMatured(saving.copy(archived = true), now))
        assertFalse(SavingMaturity.isMatured(saving.copy(type = AccountType.WALLET), now))
        assertFalse(SavingMaturity.isMatured(saving.copy(maturityAt = null), now))
    }

    @Test fun `chi bao so dao han trong cua so 24 gio`() {
        val day = 86_400_000L
        val other = saving.copy(id = 2, maturityAt = ms(maturity) - 3 * day)
        assertEquals(listOf(1L), SavingMaturity.maturedWithin(listOf(saving, other), ms(maturity) + day / 2, day).map { it.id })
    }

    @Test fun `lai don ca ky, dung o ngay dao han, rut truoc han tinh toi ngay rut`() {
        // 1/6 → 1/12 = 183 ngày; 100tr × 6% × 183/365 = 3.008.219
        assertEquals(3_008_219L, SavingMaturity.estimatedInterest(saving, 100_000_000, ms(LocalDate.of(2027, 1, 30)), zone))
        // rút 1/9: 92 ngày ⇒ 1.512.328
        assertEquals(1_512_328L, SavingMaturity.estimatedInterest(saving, 100_000_000, ms(LocalDate.of(2026, 9, 1)), zone))
        assertEquals(0L, SavingMaturity.estimatedInterest(saving.copy(interestRateBps = null), 100_000_000, ms(maturity), zone))
    }

    @Test fun `xem truoc lai tam tinh va lai ca ky, thieu lai suat thi null`() {
        val preview = SavingMaturity.interestPreview(saving, 100_000_000, ms(LocalDate.of(2026, 9, 1)), zone)
        assertEquals(InterestPreview(accrued = 1_512_328, atMaturity = 3_008_219), preview)
        assertEquals(null, SavingMaturity.interestPreview(saving.copy(interestRateBps = 0), 100_000_000, ms(maturity), zone))
        assertEquals(null, SavingMaturity.interestPreview(saving.copy(maturityAt = null), 100_000_000, ms(maturity), zone))
    }

    @Test fun `lai tam tinh thanh lai lo tren so du, dung o dao han, thieu thong tin thi null`() {
        val profit = SavingMaturity.accruedProfit(saving, 100_000_000, ms(LocalDate.of(2026, 9, 1)), zone)
        assertEquals(ProfitSummary(1_512_328, 100_000_000), profit)
        assertEquals(1.512328, profit!!.percent!!, 1e-9)
        assertEquals(3_008_219L, SavingMaturity.accruedProfit(saving, 100_000_000, ms(LocalDate.of(2027, 3, 1)), zone)?.profit)
        assertEquals(null, SavingMaturity.accruedProfit(saving.copy(termMonths = null), 100_000_000, ms(maturity), zone))
    }

    @Test fun `cong don lai lo nhieu khoan`() {
        assertEquals(ProfitSummary(150, 3_000), ProfitSummary(100, 1_000) + ProfitSummary(50, 2_000))
    }

    @Test fun `hien lai suat kieu Viet`() {
        assertEquals("6,5", SavingMaturity.formatRate(650))
        assertEquals("6,25", SavingMaturity.formatRate(625))
        assertEquals("6", SavingMaturity.formatRate(600))
    }

    @Test fun `rut truoc han lai 1 phan tram nam tren so tien rut, dung han lai cua so ca ky`() {
        // đầu kỳ 1/6; rút 30tr ngày 17/7 (46 ngày) ⇒ 30tr × 1% × 46/365 = 37.808
        val early = ms(LocalDate.of(2026, 7, 17))
        assertTrue(SavingMaturity.isEarly(saving, early))
        assertEquals(46L, SavingMaturity.daysHeld(saving, early, zone))
        assertEquals(37_808L, SavingMaturity.withdrawalInterest(saving, 30_000_000, early, zone))
        // từ ngày đáo hạn: 6% cả kỳ 183 ngày trên 100tr
        assertFalse(SavingMaturity.isEarly(saving, ms(maturity)))
        assertEquals(3_008_219L, SavingMaturity.withdrawalInterest(saving, 100_000_000, ms(LocalDate.of(2026, 12, 18)), zone))
        assertEquals(0L, SavingMaturity.withdrawalInterest(saving.copy(maturityAt = null), 30_000_000, early, zone))
    }

    @Test fun `ky moi tinh tu ngay tai tuc`() {
        assertEquals(ms(LocalDate.of(2027, 3, 18)), SavingMaturity.nextMaturity(ms(LocalDate.of(2026, 12, 18)), 3, zone))
    }
}
