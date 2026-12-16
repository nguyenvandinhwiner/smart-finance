package vn.smartfinance.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Test
import vn.smartfinance.domain.model.AccountType.DEBT_BOOK
import vn.smartfinance.domain.model.AccountType.SAVING
import vn.smartfinance.domain.model.AccountType.WALLET
import vn.smartfinance.domain.model.CategoryKind.BORROW
import vn.smartfinance.domain.model.CategoryKind.COLLECT_DEBT
import vn.smartfinance.domain.model.CategoryKind.EXPENSE
import vn.smartfinance.domain.model.CategoryKind.LEND
import vn.smartfinance.domain.model.CategoryKind.REPAY_DEBT

class NetWorthCalculatorTest {

    @Test
    fun `tong tai san rong = vi + tiet kiem + cho vay - no`() {
        val balances = listOf(
            AccountBalance(1, WALLET, 2_000_000),   // Tiền Mặt
            AccountBalance(2, WALLET, 5_000_000),   // Tiền Thẻ
            AccountBalance(3, SAVING, 50_000_000),  // Sổ tiết kiệm
        )
        val flows = listOf(
            DebtFlow("A Toàn", LEND, WALLET, -1_000_000),      // cho vay 1tr
            DebtFlow("Ngân hàng", BORROW, WALLET, 3_000_000),  // đi vay 3tr
        )

        val result = NetWorthCalculator.calculate(balances, flows)

        assertEquals(7_000_000L, result.wallets)
        assertEquals(50_000_000L, result.savings)
        assertEquals(1_000_000L, result.receivables)
        assertEquals(3_000_000L, result.payables)
        assertEquals(55_000_000L, result.total)
    }

    @Test
    fun `thu no va tra no lam giam khoan con lai`() {
        val flows = listOf(
            DebtFlow("Phòng Kỹ thuật", LEND, WALLET, -993_000),
            DebtFlow("Phòng Kỹ thuật", COLLECT_DEBT, WALLET, 693_000),
            DebtFlow("B", BORROW, WALLET, 1_000_000),
            DebtFlow("B", REPAY_DEBT, WALLET, -400_000),
        )

        val result = NetWorthCalculator.calculate(emptyList(), flows)

        assertEquals(300_000L, result.receivables)
        assertEquals(600_000L, result.payables)
        assertEquals(-300_000L, result.total)
    }

    @Test
    fun `khoan no da tat toan khong con trong danh sach`() {
        val flows = listOf(
            DebtFlow("C", LEND, WALLET, -500_000),
            DebtFlow("C", COLLECT_DEBT, WALLET, 500_000),
        )

        assertEquals(emptyMap<String, Long>(), NetWorthCalculator.outstandingByPerson(flows))
    }

    @Test
    fun `ten nguoi duoc chuan hoa khi gom nhom`() {
        val flows = listOf(
            DebtFlow("  A Toàn ", LEND, WALLET, -90_000),
            DebtFlow("a toàn", LEND, WALLET, -500_000),
        )

        assertEquals(mapOf("a toàn" to 590_000L), NetWorthCalculator.outstandingByPerson(flows))
    }

    @Test
    fun `cho vay va di vay cung mot nguoi duoc bu tru`() {
        val flows = listOf(
            DebtFlow("D", LEND, WALLET, -800_000),
            DebtFlow("D", BORROW, WALLET, 300_000),
        )

        val result = NetWorthCalculator.calculate(emptyList(), flows)

        assertEquals(500_000L, result.receivables)
        assertEquals(0L, result.payables)
    }

    @Test
    fun `so no DEBT_BOOK tinh theo dau so du va khong cong trung giao dich ben trong`() {
        val balances = listOf(
            AccountBalance(1, WALLET, 1_000_000),
            AccountBalance(4, DEBT_BOOK, 2_000_000),   // người khác nợ mình đầu kỳ
            AccountBalance(5, DEBT_BOOK, -700_000),    // mình nợ đầu kỳ
        )
        val flows = listOf(DebtFlow("E", LEND, DEBT_BOOK, -2_000_000)) // đã nằm trong số dư sổ

        val result = NetWorthCalculator.calculate(balances, flows)

        assertEquals(2_000_000L, result.receivables)
        assertEquals(700_000L, result.payables)
        assertEquals(2_300_000L, result.total)
    }

    @Test
    fun `giao dich khong phai no bi bo qua`() {
        val flows = listOf(DebtFlow("F", EXPENSE, WALLET, -100_000))

        assertEquals(0L, NetWorthCalculator.calculate(emptyList(), flows).total)
    }
}
