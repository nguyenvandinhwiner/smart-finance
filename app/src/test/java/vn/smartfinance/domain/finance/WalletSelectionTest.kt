package vn.smartfinance.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.model.AccountType

class WalletSelectionTest {

    private val accounts = listOf(
        Account(id = 1, profileId = 1, name = "Tiền mặt", type = AccountType.WALLET, sortOrder = 2),
        Account(id = 2, profileId = 1, name = "MB Bank", type = AccountType.WALLET, sortOrder = 1),
        Account(id = 3, profileId = 1, name = "Sổ 6 tháng", type = AccountType.SAVING),
        Account(id = 4, profileId = 1, name = "Ví cũ", type = AccountType.WALLET, archived = true),
    )
    private val balances = listOf(
        AccountBalance(1, AccountType.WALLET, 500_000),
        AccountBalance(2, AccountType.WALLET, 9_500_000),
        AccountBalance(3, AccountType.SAVING, 50_000_000),
    )

    @Test
    fun `chi chon duoc vi thuong chua luu tru theo thu tu sap xep`() {
        assertEquals(listOf(2L, 1L), WalletSelection.choices(accounts).map { it.id })
    }

    @Test
    fun `chua chon hoac vi khong con hop le thi hien tong moi vi`() {
        assertNull(WalletSelection.resolve(null, accounts))
        assertNull(WalletSelection.resolve(3, accounts))
        assertNull(WalletSelection.resolve(4, accounts))
        assertNull(WalletSelection.resolve(99, accounts))
        assertEquals(10_000_000L, WalletSelection.amount(null, balances, allWallets = 10_000_000))
    }

    @Test
    fun `chon mot vi thi hien so du cua vi do`() {
        val selected = WalletSelection.resolve(2, accounts)
        assertEquals(2L, selected?.id)
        assertEquals(9_500_000L, WalletSelection.amount(selected, balances, allWallets = 10_000_000))
    }
}
