package vn.smartfinance.domain.usecase

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.finance.DebtEntry
import vn.smartfinance.domain.finance.DebtLoan
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.Transaction

class RecordDebtRepaymentUseCaseTest {

    private val ledger = FakeLedger(
        listOf(
            Category(id = 1, profileId = 1, name = "Vay & Nợ", kind = CategoryKind.LEND, color = "", icon = ""),
            Category(id = 2, profileId = 1, name = "Vay & Nợ (cha)", kind = CategoryKind.COLLECT_DEBT, color = "", icon = ""),
            Category(id = 3, profileId = 1, parentId = 1, name = "Thu Nợ", kind = CategoryKind.COLLECT_DEBT, color = "", icon = ""),
            Category(id = 4, profileId = 1, parentId = 1, name = "Trả Nợ", kind = CategoryKind.REPAY_DEBT, color = "", icon = ""),
        ),
    )
    private val record = RecordDebtRepaymentUseCase(ledger, ledger)

    @Test
    fun `khoan phai thu tao Thu No duong gan dung ma khoan`() = runTest {
        val result = record(1, "A Toàn", loan(effect = 5_000_000, code = "100"), 2_000_000, walletId = 10, timestamp = 9)
        assertTrue(result is AppResult.Success)
        val tx = ledger.transactions.single()
        assertEquals(2_000_000L, tx.amount)
        assertEquals("Ưu tiên danh mục con", 3L, tx.categoryId)
        assertEquals("100", tx.linkedTransactionCode)
        assertEquals("A Toàn", tx.personName)
        assertEquals(10L, tx.walletId)
    }

    @Test
    fun `khoan phai tra tao Tra No am`() = runTest {
        record(1, "Phòng Kỹ thuật", loan(effect = -3_000_000, code = "300"), 3_000_000, walletId = 11, timestamp = 9)
        val tx = ledger.transactions.single()
        assertEquals(-3_000_000L, tx.amount)
        assertEquals(4L, tx.categoryId)
    }

    @Test
    fun `chan so tien vuot qua so con lai hoac khoan da tat toan`() = runTest {
        assertValidation(record(1, "A", loan(effect = 1_000, code = "1"), 1_001, 10, 1))
        assertValidation(record(1, "A", loan(effect = 0, code = "1"), 1, 10, 1))
        assertValidation(record(1, "A", loan(effect = 1_000, code = "1"), 0, 10, 1))
        assertTrue(ledger.transactions.isEmpty())
    }

    @Test
    fun `nguoi khong ro ten giu personName null`() = runTest {
        record(1, null, loan(effect = 500, code = null), 500, 10, 1)
        assertEquals(null, ledger.transactions.single().personName)
        assertEquals(null, ledger.transactions.single().linkedTransactionCode)
    }

    private fun assertValidation(result: AppResult<*>) {
        assertTrue((result as? AppResult.Failure)?.error is AppError.Validation)
    }

    private fun loan(effect: Long, code: String?) = DebtLoan(
        code,
        listOf(
            DebtEntry(
                Transaction(profileId = 1, timestamp = 1, amount = -effect, walletId = 10, categoryId = 1, linkedTransactionCode = code),
                CategoryKind.LEND,
                effect,
            ),
        ),
    )
}
