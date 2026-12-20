package vn.smartfinance.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Test
import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.domain.model.Transaction
import java.time.LocalDate
import java.time.ZoneOffset

class WalletHistoryTest {
    private val zone = ZoneOffset.UTC
    private val cash = Account(id = 1, profileId = 1, name = "Tiền mặt", type = AccountType.WALLET, initialBalance = 500_000)
    private val bank = Account(id = 2, profileId = 1, name = "Ngân hàng", type = AccountType.WALLET, sortOrder = 1)
    private val saving = Account(id = 3, profileId = 1, name = "Tiết kiệm", type = AccountType.SAVING, sortOrder = 2)
    private val debt = Account(id = 4, profileId = 1, name = "Sổ nợ", type = AccountType.DEBT_BOOK)
    private val old = Account(id = 5, profileId = 1, name = "Ví cũ", type = AccountType.WALLET, archived = true)

    private fun tx(day: LocalDate, amount: Long, wallet: Long) =
        Transaction(profileId = 1, timestamp = day.atStartOfDay(zone).toInstant().toEpochMilli(), amount = amount, walletId = wallet, categoryId = 1)

    @Test fun `chi cho chon vi va tiet kiem chua luu tru`() {
        assertEquals(listOf(1L, 2L, 3L), WalletHistory.selectable(listOf(debt, saving, old, bank, cash)).map { it.id })
    }

    @Test fun `so du tung vi tai moc cuoi thang`() {
        val ends = listOf(LocalDate.of(2026, 1, 31), LocalDate.of(2026, 2, 28), LocalDate.of(2026, 3, 10))
        val txs = listOf(
            tx(LocalDate.of(2026, 1, 5), 10_000_000, 2),
            tx(LocalDate.of(2026, 2, 28), -2_000_000, 2),
            tx(LocalDate.of(2026, 3, 1), -100_000, 1),
            tx(LocalDate.of(2026, 3, 11), 999, 1), // sau mốc cuối: không tính
        )
        val series = WalletHistory.series(listOf(cash, bank), txs, ends, zone)
        assertEquals(listOf(500_000L, 500_000L, 400_000L), series[0].values)
        assertEquals(listOf(10_000_000L, 8_000_000L, 8_000_000L), series[1].values)
        assertEquals("Ngân hàng", series[1].name)
    }

    @Test fun `khong chon vi thi khong co duong nao`() {
        assertEquals(emptyList<WalletSeries>(), WalletHistory.series(emptyList(), emptyList(), listOf(LocalDate.of(2026, 1, 1)), zone))
    }
}
