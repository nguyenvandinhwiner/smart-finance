package vn.smartfinance.domain.usecase

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.ai.AiDraftEntry
import vn.smartfinance.domain.ai.AiEntryResolver
import vn.smartfinance.domain.ai.WalletHint
import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.TransactionSource

class SaveAiEntriesUseCaseTest {
    private val categories = listOf(
        Category(id = 1, profileId = P, name = "Ăn Uống", kind = CategoryKind.EXPENSE, color = "#000", icon = "x", parentId = 9),
        Category(id = 2, profileId = P, name = "Khác", kind = CategoryKind.EXPENSE, color = "#000", icon = "x"),
        Category(id = 3, profileId = P, name = "Vay & Nợ", kind = CategoryKind.LEND, color = "#000", icon = "x"),
        Category(id = 4, profileId = P, name = "Cho Vay", kind = CategoryKind.LEND, color = "#000", icon = "x", parentId = 3),
        Category(id = 5, profileId = P, name = "Thu Nhập Khác", kind = CategoryKind.INCOME, color = "#000", icon = "x"),
    )
    private val accounts = listOf(
        Account(id = 10, profileId = P, name = "Tiền Mặt", type = AccountType.WALLET),
        Account(id = 11, profileId = P, name = "Tiền Thẻ", type = AccountType.WALLET),
    )
    private val ledger = FakeLedger(categories)
    private val useCase = SaveAiEntriesUseCase(ledger)

    private fun resolve(entry: AiDraftEntry) = requireNotNull(AiEntryResolver.resolve(entry, categories, accounts))

    @Test fun `resolver signs amounts and picks wallets and fallback categories`() {
        val treat = resolve(AiDraftEntry(28_000, CategoryKind.EXPENSE, "an uong", "chè", null, null))
        assertEquals(-28_000L, treat.amount)
        assertEquals(1L, treat.categoryId)
        assertEquals(10L, treat.walletId)
        val loan = resolve(AiDraftEntry(500_000, CategoryKind.LEND, null, null, "Toàn", WalletHint.CARD))
        assertEquals(4L, loan.categoryId)
        assertEquals(11L, loan.walletId)
        assertEquals(-500_000L, loan.amount)
        assertEquals(2L, resolve(AiDraftEntry(1_000, CategoryKind.EXPENSE, "Không Có", null, null, null)).categoryId)
        assertEquals(5_000L, resolve(AiDraftEntry(5_000, CategoryKind.INCOME, null, null, null, null)).amount)
    }

    @Test fun `saves all entries as AI with loan code and skips double save`() = runTest {
        val entries = listOf(
            resolve(AiDraftEntry(28_000, CategoryKind.EXPENSE, "Ăn Uống", "chè", null, null)),
            resolve(AiDraftEntry(500_000, CategoryKind.LEND, "Cho Vay", "mua trà", "Toàn", WalletHint.CARD)),
        )
        val first = useCase(P, entries, now = T0) as AppResult.Success
        assertEquals(SaveAiEntriesResult(2, 0), first.data)
        assertEquals(TransactionSource.AI, ledger.transactions.first().source)
        val loan = ledger.transactions.single { it.categoryId == 4L }
        assertNotNull(loan.linkedTransactionCode)
        assertEquals("2", loan.transactionType)
        assertEquals("Toàn", loan.personName)
        assertNull(ledger.transactions.single { it.categoryId == 1L }.linkedTransactionCode)

        val again = useCase(P, entries, now = T0 + 60_000) as AppResult.Success
        assertEquals(SaveAiEntriesResult(0, 2), again.data)
        assertEquals(2, ledger.transactions.size)
    }

    private companion object {
        const val P = 1L
        const val T0 = 1_700_000_000_000L
    }
}
