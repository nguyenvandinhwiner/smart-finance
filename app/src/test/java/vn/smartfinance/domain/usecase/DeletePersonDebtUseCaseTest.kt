package vn.smartfinance.domain.usecase

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.finance.DebtEntry
import vn.smartfinance.domain.finance.DebtLoan
import vn.smartfinance.domain.finance.PersonDebt
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.Transaction

class DeletePersonDebtUseCaseTest {

    private val ledger = FakeLedger(emptyList())
    private val delete = DeletePersonDebtUseCase(ledger)

    private fun tx(amount: Long, person: String, code: String) =
        Transaction(profileId = 1, timestamp = 1, amount = amount, walletId = 3, categoryId = 10, personName = person, linkedTransactionCode = code)

    private fun personOf(name: String): PersonDebt {
        val entries = ledger.transactions.filter { it.personName == name }
            .map { DebtEntry(it, if (it.amount < 0) CategoryKind.LEND else CategoryKind.COLLECT_DEBT, -it.amount) }
        return PersonDebt(name.lowercase(), name, entries.groupBy { it.transaction.linkedTransactionCode }.map { (code, list) -> DebtLoan(code, list) })
    }

    @Test fun `xoa moi giao dich cua mot nguoi, giu nguoi khac`() = runTest {
        ledger.addAll(listOf(tx(-500, "An", "L1"), tx(200, "An", "L1"), tx(-300, "An", "L2"), tx(-900, "Bình", "L3")))
        val result = delete(1, personOf("An"))
        assertEquals(3, (result as AppResult.Success).data.size)
        assertEquals(listOf("Bình"), ledger.transactions.map { it.personName })
    }

    @Test fun `hoan tac ghi lai dung noi dung da xoa`() = runTest {
        ledger.addAll(listOf(tx(-500, "An", "L1"), tx(200, "An", "L1")))
        val removed = (delete(1, personOf("An")) as AppResult.Success).data
        assertTrue(ledger.transactions.isEmpty())
        assertTrue(delete.restore(removed) is AppResult.Success)
        assertEquals(listOf(-500L, 200L), ledger.transactions.map { it.amount })
        assertEquals(setOf("L1"), ledger.transactions.map { it.linkedTransactionCode }.toSet())
    }

    @Test fun `khong xoa giao dich cua ho so khac`() = runTest {
        ledger.addAll(listOf(tx(-500, "An", "L1").copy(profileId = 2)))
        val removed = (delete(1, personOf("An")) as AppResult.Success).data
        assertTrue(removed.isEmpty())
        assertEquals(1, ledger.transactions.size)
    }
}
