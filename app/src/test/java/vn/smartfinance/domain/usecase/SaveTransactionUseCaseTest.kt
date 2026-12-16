package vn.smartfinance.domain.usecase

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.TransactionStatus

class SaveTransactionUseCaseTest {

    private val ledger = FakeLedger(
        listOf(
            cat(1, "Ăn Uống", CategoryKind.EXPENSE),
            cat(2, "Lương", CategoryKind.INCOME),
            cat(3, "Cho Vay", CategoryKind.LEND),
            cat(4, "Đi Vay", CategoryKind.BORROW),
            cat(5, "Điều Chỉnh Số Dư", CategoryKind.ADJUSTMENT),
        ),
    )
    private val save = SaveTransactionUseCase(ledger, ledger)

    @Test
    fun `dau so tien theo loai danh muc`() = runTest {
        save(draft(EntryType.EXPENSE, category = 1))
        save(draft(EntryType.INCOME, category = 2))
        save(draft(EntryType.EXPENSE, category = 5))
        save(draft(EntryType.INCOME, category = 5))
        assertEquals(listOf(-100L, 100L, -100L, 100L), ledger.transactions.map { it.amount })
        assertTrue(ledger.transactions.all { it.status == TransactionStatus.CONFIRMED && it.linkedTransactionCode == null })
    }

    @Test
    fun `cho vay moi duoc cap ma khoan va type 2`() = runTest {
        save(draft(EntryType.DEBT, category = 3, person = " A Toàn "))
        save(draft(EntryType.DEBT, category = 4, person = "Phòng Kỹ thuật"))
        val (lend, borrow) = ledger.transactions
        assertEquals(-100L, lend.amount)
        assertEquals("A Toàn", lend.personName)
        assertNotNull(lend.linkedTransactionCode)
        assertTrue(lend.linkedTransactionCode!!.all(Char::isDigit))
        assertEquals("2", lend.transactionType)
        assertEquals(100L, borrow.amount)
        assertNull(borrow.transactionType)
    }

    @Test
    fun `giao dich no bat buoc co doi tuong va danh muc no`() = runTest {
        assertValidation(save(draft(EntryType.DEBT, category = 3, person = " ")))
        assertValidation(save(draft(EntryType.DEBT, category = 1, person = "A")))
        assertValidation(save(draft(EntryType.EXPENSE, category = 1, amount = 0)))
        assertValidation(save(draft(EntryType.EXPENSE, category = null)))
        assertTrue(ledger.transactions.isEmpty())
    }

    @Test
    fun `chuyen khoan noi bo tao 2 ve chung ma va tu tao danh muc`() = runTest {
        save(draft(EntryType.TRANSFER, category = null, toWallet = 11))
        save(draft(EntryType.TRANSFER, category = null, toWallet = 11))
        val (out, into) = ledger.transactions.take(2)
        assertEquals(-100L to 10L, out.amount to out.walletId)
        assertEquals(100L to 11L, into.amount to into.walletId)
        assertEquals(out.linkedTransactionCode, into.linkedTransactionCode)
        assertTrue(out.excludeFromReport && into.excludeFromReport)
        val transferCategories = ledger.allCategories.filter { it.name == SaveTransactionUseCase.TRANSFER_NAME }
        assertEquals("Danh mục chỉ tạo một lần", 1, transferCategories.size)
        assertEquals(CategoryKind.ADJUSTMENT, transferCategories.single().kind)
        assertValidation(save(draft(EntryType.TRANSFER, category = null, toWallet = 10)))
    }

    @Test
    fun `sua giao dich cho ghi chu giu ma goc va chuyen sang CONFIRMED`() = runTest {
        ledger.add(
            vn.smartfinance.domain.model.Transaction(
                profileId = 1, timestamp = 5, amount = -100, walletId = 10, categoryId = 1,
                status = TransactionStatus.PENDING_NOTE, linkedTransactionCode = "777", dedupHash = "h",
            ),
        )
        val original = ledger.transactions.single()
        save(draft(EntryType.EXPENSE, category = 1, amount = 250, note = "Bún chả").copy(original = original))
        val edited = ledger.transactions.single()
        assertEquals(original.id, edited.id)
        assertEquals(-250L, edited.amount)
        assertEquals("777", edited.linkedTransactionCode)
        assertEquals("h", edited.dedupHash)
        assertEquals(TransactionStatus.CONFIRMED, edited.status)
    }

    private fun assertValidation(result: AppResult<*>) {
        assertTrue("Phải lỗi Validation: $result", (result as? AppResult.Failure)?.error is AppError.Validation)
    }

    private fun draft(
        type: EntryType, category: Long?, amount: Long = 100, person: String? = null,
        toWallet: Long? = null, note: String? = null,
    ) = TransactionDraft(
        profileId = 1, type = type, amount = amount, walletId = 10, timestamp = 1, categoryId = category,
        toWalletId = toWallet, personName = person, note = note,
    )

    private fun cat(id: Long, name: String, kind: CategoryKind) =
        Category(id = id, profileId = 1, parentId = 100, name = name, kind = kind, color = "", icon = "")
}
