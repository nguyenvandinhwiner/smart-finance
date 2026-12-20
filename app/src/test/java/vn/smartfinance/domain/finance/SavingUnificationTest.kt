package vn.smartfinance.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.domain.model.AssetClass
import vn.smartfinance.domain.model.Investment
import java.time.LocalDate
import java.time.ZoneOffset

class SavingUnificationTest {
    private val zone = ZoneOffset.UTC
    private val start = LocalDate.of(2026, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()

    private fun saving(name: String, rateBps: Int, term: Int) = Investment(
        id = 7, profileId = 3, assetClass = AssetClass.SAVING, name = name, costBasis = 100_000_000,
        interestRateBps = rateBps, startAt = start, termMonths = term, updatedAt = 0,
    )

    @Test fun `doi thanh so tiet kiem giu gia tri goc cong lai`() {
        val today = LocalDate.of(2026, 1, 1).plusDays(365)
        val account = SavingUnification.toAccount(saving("Sổ VCB", 600, 12), listOf("Tiền Mặt"), today, zone, 4)
        assertEquals(AccountType.SAVING, account.type)
        assertEquals("Sổ VCB", account.name)
        assertEquals(3L, account.profileId)
        assertEquals(106_000_000L, account.initialBalance)
        assertEquals(600, account.interestRateBps)
        assertEquals(12, account.termMonths)
        assertEquals(LocalDate.of(2027, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli(), account.maturityAt)
        assertEquals(4, account.sortOrder)
    }

    @Test fun `khong ky han khong lai thi de trong`() {
        val account = SavingUnification.toAccount(saving("  ", 0, 0), emptyList(), LocalDate.of(2026, 6, 1), zone, 0)
        assertEquals("Sổ tiết kiệm", account.name)
        assertEquals(100_000_000L, account.initialBalance)
        assertNull(account.interestRateBps)
        assertNull(account.termMonths)
        assertNull(account.maturityAt)
    }

    @Test fun `ten trung thi them so thu tu`() {
        assertEquals("Tiết Kiệm", SavingUnification.uniqueName("Tiết Kiệm", listOf("Tiền Mặt")))
        assertEquals("Tiết Kiệm (2)", SavingUnification.uniqueName("Tiết Kiệm", listOf("Tiết Kiệm")))
        assertEquals("Tiết Kiệm (3)", SavingUnification.uniqueName("Tiết Kiệm", listOf("Tiết Kiệm", "Tiết Kiệm (2)")))
    }
}
