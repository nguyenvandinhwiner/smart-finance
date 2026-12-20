package vn.smartfinance.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.Transaction

class HomeDashboardTest {

    private fun cat(id: Long, kind: CategoryKind, name: String = "c$id") =
        Category(id = id, profileId = 1, name = name, kind = kind, color = "#000000", icon = "x")
    private fun tx(amount: Long, category: Long, wallet: Long = 1) =
        Transaction(profileId = 1, timestamp = 0, amount = amount, walletId = wallet, categoryId = category)

    private val categories = listOf(cat(1, CategoryKind.EXPENSE), cat(2, CategoryKind.INCOME), cat(3, CategoryKind.LEND))
    private val accounts = listOf(
        Account(id = 1, profileId = 1, name = "Ví", type = AccountType.WALLET),
        Account(id = 9, profileId = 1, name = "Sổ nợ", type = AccountType.DEBT_BOOK),
    )

    @Test fun `loi chao theo gio`() {
        assertEquals("Chào buổi sáng", HomeDashboard.greeting(7))
        assertEquals("Chào buổi trưa", HomeDashboard.greeting(12))
        assertEquals("Chào buổi chiều", HomeDashboard.greeting(15))
        assertEquals("Chào buổi tối", HomeDashboard.greeting(21))
        assertEquals("Chào buổi tối", HomeDashboard.greeting(2))
    }

    @Test fun `thay doi tai san thang bo qua cho vay o vi that nhung tinh so no`() {
        val month = listOf(tx(10_000_000, 2), tx(-2_000_000, 1), tx(-500_000, 3), tx(300_000, 3, wallet = 9))
        val change = HomeDashboard.monthChange(current = 108_300_000, monthTransactions = month, categories = categories, accounts = accounts)
        assertEquals(8_300_000L, change.delta)
        assertEquals(8.3, change.percent!!, 0.001)
    }

    @Test fun `dau thang khong co tai san thi khong tinh phan tram`() {
        val change = HomeDashboard.monthChange(5_000_000, listOf(tx(5_000_000, 2)), categories, accounts)
        assertNull(change.percent)
    }

    @Test fun `ba nhom lon nhat va gop phan con lai thanh Khac`() {
        val shares = listOf(500L, 160L, 65L, 50L, 25L).mapIndexed { i, a -> CategoryShare(cat(i + 10L, CategoryKind.EXPENSE), a, 0.0, 0) }
        val slices = HomeDashboard.spendingSlices(shares)
        assertEquals(listOf(500L, 160L, 65L, 75L), slices.map { it.amount })
        assertNull(slices.last().category)
        assertEquals(100.0, slices.sumOf { it.percent }, 0.001)
        assertEquals(emptyList<SpendingSlice>(), HomeDashboard.spendingSlices(emptyList()))
    }

    @Test fun `giao dich cua lat - danh muc con tinh vao cha, Khac la phan con lai, moi nhat truoc`() {
        val cats = listOf(
            cat(1, CategoryKind.EXPENSE, "Ăn uống"), cat(2, CategoryKind.INCOME),
            Category(id = 4, profileId = 1, parentId = 1, name = "Cà phê", kind = CategoryKind.EXPENSE, color = "#0", icon = "x"),
            cat(5, CategoryKind.EXPENSE, "Đi lại"), cat(6, CategoryKind.EXPENSE, "Giải trí"),
        )
        fun at(t: Long, amount: Long, category: Long) = Transaction(profileId = 1, timestamp = t, amount = amount, walletId = 1, categoryId = category)
        val month = listOf(at(1, -100, 1), at(3, -50, 4), at(2, -80, 5), at(4, -30, 6), at(5, 1_000, 2))
        val slices = listOf(SpendingSlice(cats[0], 150, 57.7), SpendingSlice(null, 110, 42.3))
        assertEquals(listOf(-50L, -100L), HomeDashboard.sliceTransactions(month, cats, slices[0], slices).map { it.amount })
        assertEquals(listOf(-30L, -80L), HomeDashboard.sliceTransactions(month, cats, slices[1], slices).map { it.amount })
    }
}
