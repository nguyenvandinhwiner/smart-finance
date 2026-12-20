package vn.smartfinance.domain.usecase

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.finance.CategorySuggestion
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.Transaction

class ApplyCategorySuggestionUseCaseTest {
    private val essentials = Category(1, P, null, "Thiết Yếu", CategoryKind.EXPENSE, "#2BB673", "home")
    private val ledger = FakeLedger(listOf(essentials))
    private val apply = ApplyCategorySuggestionUseCase(ledger, ledger)

    @Test fun `them danh muc con duoi cha co san va chuyen giao dich khop`() = runTest {
        ledger.transactions += listOf(tx(10), tx(11), tx(12))
        val result = apply(P, suggestion(parentId = 1, matched = listOf(10, 11)))
        assertEquals(2, (result as AppResult.Success).data)
        val child = ledger.allCategories.single { it.name == "Cà Phê" }
        assertEquals(1L, child.parentId)
        assertEquals("#2BB673", child.color)
        assertEquals(listOf(child.id, child.id, 1L), ledger.transactions.map { it.categoryId })
    }

    @Test fun `tao nhom cha moi khi chua co`() = runTest {
        apply(P, suggestion(parentId = null, parentName = "Con Cái", name = "Học Phí"))
        val parent = ledger.allCategories.single { it.name == "Con Cái" }
        assertEquals(null, parent.parentId)
        assertEquals(parent.id, ledger.allCategories.single { it.name == "Học Phí" }.parentId)
    }

    @Test fun `khong them trung ten da co`() = runTest {
        assertTrue(apply(P, suggestion(parentId = 1, name = "thiết yếu")) is AppResult.Failure)
        assertEquals(1, ledger.allCategories.size)
    }

    private fun suggestion(parentId: Long?, parentName: String = "Thiết Yếu", name: String = "Cà Phê", matched: List<Long> = emptyList()) =
        CategorySuggestion(name, parentName, parentId, CategoryKind.EXPENSE, "Thiết Yếu", listOf("ca phe"), "", matched)

    private fun tx(id: Long) = Transaction(id = id, profileId = P, timestamp = 0, amount = -30_000, walletId = 1, categoryId = 1)

    private companion object {
        const val P = 1L
    }
}
