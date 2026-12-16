package vn.smartfinance.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Test
import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.Transaction

class DebtBookBuilderTest {

    private val categories = listOf(
        cat(1, CategoryKind.LEND), cat(2, CategoryKind.COLLECT_DEBT),
        cat(3, CategoryKind.BORROW), cat(4, CategoryKind.REPAY_DEBT), cat(5, CategoryKind.EXPENSE),
    ).associateBy { it.id }
    private val accounts = mapOf(10L to AccountType.WALLET, 11L to AccountType.SAVING, 20L to AccountType.DEBT_BOOK)

    @Test
    fun `gom theo nguoi va theo ma khoan, tinh so con lai`() {
        val txs = listOf(
            tx(1, t = 1, amount = -5_000_000, category = 1, person = "A Toàn", code = "100"),
            tx(2, t = 2, amount = 2_000_000, category = 2, person = "a toàn ", code = "100"),
            tx(3, t = 3, amount = -1_000_000, category = 1, person = "A Toàn", code = "200"),
            tx(4, t = 4, amount = 1_000_000, category = 2, person = "A Toàn", code = "200"),
            tx(5, t = 5, amount = 3_000_000, category = 3, person = "Phòng Kỹ thuật", code = "300", wallet = 11),
        )
        val people = DebtBookBuilder.build(txs, categories, accounts)

        val toan = people.first { it.key == "a toàn" }
        assertEquals("Tên hiển thị lấy cách viết gần nhất", "A Toàn", toan.displayName)
        assertEquals(3_000_000L, toan.outstanding)
        assertEquals("Khoản còn nợ đứng trước khoản đã tất toán", listOf("100", "200"), toan.loans.map { it.code })
        assertEquals(5_000_000L, toan.loans[0].principal)
        assertEquals(0L, toan.loans[1].outstanding)

        val phong = people.first { it.key == "phòng kỹ thuật" }
        assertEquals(-3_000_000L, phong.outstanding)
        assertEquals(11L, phong.loans.single().originWalletId)

        assertEquals(DebtSummary(receivable = 3_000_000, payable = 3_000_000), DebtBookBuilder.summarize(people))
    }

    @Test
    fun `tai khoan so no dung dau nguoc va bo qua giao dich khong phai no`() {
        val txs = listOf(
            tx(1, t = 1, amount = 700_000, category = 1, person = "Ban tác chiến", wallet = 20),
            tx(2, t = 2, amount = -50_000, category = 5, person = "Ban tác chiến"),
        )
        val person = DebtBookBuilder.build(txs, categories, accounts).single()
        assertEquals(700_000L, person.outstanding)
        assertEquals(1, person.loans.single().entries.size)
    }

    @Test
    fun `khong co ten va khong co ma duoc gom vao nhom chung`() {
        val txs = listOf(
            tx(1, t = 1, amount = -100_000, category = 1, person = null),
            tx(2, t = 2, amount = -200_000, category = 1, person = "  "),
        )
        val person = DebtBookBuilder.build(txs, categories, accounts).single()
        assertEquals(DebtBookBuilder.UNKNOWN_PERSON, person.displayName)
        assertEquals(null, person.loans.single().code)
        assertEquals(300_000L, person.outstanding)
    }

    @Test
    fun `nguoi con no dung truoc nguoi da tat toan`() {
        val txs = listOf(
            tx(1, t = 1, amount = -100_000, category = 1, person = "B", code = "1"),
            tx(2, t = 9, amount = -100_000, category = 1, person = "C", code = "2"),
            tx(3, t = 10, amount = 100_000, category = 2, person = "C", code = "2"),
        )
        assertEquals(listOf("b", "c"), DebtBookBuilder.build(txs, categories, accounts).map { it.key })
    }

    private fun cat(id: Long, kind: CategoryKind) =
        Category(id = id, profileId = 1, name = kind.name, kind = kind, color = "", icon = "")

    private fun tx(id: Long, t: Long, amount: Long, category: Long, person: String?, code: String? = null, wallet: Long = 10) =
        Transaction(
            id = id, profileId = 1, timestamp = t, amount = amount, walletId = wallet,
            categoryId = category, personName = person, linkedTransactionCode = code,
        )
}
