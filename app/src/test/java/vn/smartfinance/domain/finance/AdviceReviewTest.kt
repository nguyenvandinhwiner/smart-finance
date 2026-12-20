package vn.smartfinance.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.smartfinance.domain.ai.advice.AdviceInput
import vn.smartfinance.domain.ai.advice.AdvicePlan
import vn.smartfinance.domain.ai.advice.BudgetIdea
import vn.smartfinance.domain.ai.advice.CategoryIdea
import vn.smartfinance.domain.ai.advice.CategoryStat
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.Transaction

class AdviceReviewTest {
    private val essentials = Category(1, P, null, "Thiết Yếu", CategoryKind.EXPENSE, "#000", "home")
    private val food = Category(2, P, 1, "Ăn Uống", CategoryKind.EXPENSE, "#000", "restaurant")
    private val salary = Category(3, P, null, "Lương", CategoryKind.INCOME, "#000", "work")
    private val cats = listOf(essentials, food, salary)
    private val input = AdviceInput(
        3, 10_000_000, 4_000_000,
        listOf(
            CategoryStat("Thiết Yếu", null, CategoryKind.EXPENSE, 100_000, 2_100_000, 3, null, emptyList()),
            CategoryStat("Ăn Uống", "Thiết Yếu", CategoryKind.EXPENSE, 2_000_000, 0, 40, 1_500_000, emptyList()),
            CategoryStat("Lương", null, CategoryKind.INCOME, 10_000_000, 10_000_000, 3, null, emptyList()),
        ),
    )
    private val txs = listOf(
        tx(10, 2, "Cà phê sáng"), tx(11, 2, "cafe highlands"), tx(12, 2, "Phở bò"), tx(13, 1, "ca phe"),
    )

    @Test fun `danh muc con dat duoi nhom cap 1 va chi chuyen giao dich khop cum tu trong danh muc nguon`() {
        val plan = plan(categories = listOf(CategoryIdea("Ăn Uống", "Cà Phê", "Thiết Yếu › Ăn Uống", listOf("cà phê", "cafe", "ca"), "uống nhiều")))
        val s = AdviceReview.review(plan, input, cats, txs).categories.single()
        assertEquals(1L, s.parentId) // "Ăn Uống" là cấp 2 ⇒ đặt dưới cha "Thiết Yếu"
        assertEquals("Thiết Yếu", s.parentName)
        assertEquals(listOf("ca phe", "cafe"), s.keywords) // "ca" quá ngắn
        assertEquals(listOf(10L, 11L), s.matchedTransactionIds) // id 13 ở danh mục khác
    }

    @Test fun `bo ten trung, ten rong va tao nhom cha moi khi chua co`() {
        val plan = plan(
            categories = listOf(
                CategoryIdea("Thiết Yếu", "ăn uống", "", emptyList(), ""),
                CategoryIdea("Thiết Yếu", " ", "", emptyList(), ""),
                CategoryIdea("Con Cái", "Học Phí", "", emptyList(), "có con đi học"),
                CategoryIdea("Con Cái", "Học Phí", "", emptyList(), "trùng"),
            ),
        )
        val s = AdviceReview.review(plan, input, cats, txs).categories.single()
        assertNull(s.parentId)
        assertEquals("Con Cái", s.parentName)
        assertTrue(s.matchedTransactionIds.isEmpty())
    }

    @Test fun `han muc bi kep quanh muc chi trung binh va lam tron, bo danh muc thu va danh muc la`() {
        val plan = plan(
            budgets = listOf(
                BudgetIdea("Thiết Yếu › Ăn Uống", 100_000, "quá thấp"),
                BudgetIdea("Thiết Yếu", 1_888_001, "nhóm"),
                BudgetIdea("Lương", 5_000_000, "thu"),
                BudgetIdea("Không Có", 5_000_000, "lạ"),
            ),
        )
        val budgets = AdviceReview.review(plan, input, cats, txs).budgets
        assertEquals(2, budgets.size)
        assertEquals(1_000_000, budgets[0].limit) // 50% của 2.000.000
        assertEquals(1_500_000L, budgets[0].currentLimit)
        assertEquals(1_890_000, budgets[1].limit) // làm tròn lên 10.000, theo mức chi cả nhóm
        assertEquals(2_100_000, budgets[1].monthlyAverage)
    }

    @Test fun `luat offline goi y han muc cho nhom chi lon, thap hon 10 phan tram`() {
        val offline = AdviceReview.offlinePlan(input)
        assertEquals(listOf("Thiết Yếu"), offline.budgets.map { it.category })
        assertEquals(1_890_000, offline.budgets.single().limit)
        assertFalse(offline.summary.isBlank())
    }

    @Test fun `khop tu khoa theo cum tu tron ven tren dang khong dau`() {
        assertTrue(AdviceReview.matches("Cà phê sáng", listOf("ca phe")))
        assertFalse(AdviceReview.matches("cafe", listOf("ca")))
        assertFalse(AdviceReview.matches(null, listOf("ca phe")))
    }

    private fun plan(categories: List<CategoryIdea> = emptyList(), budgets: List<BudgetIdea> = emptyList()) =
        AdvicePlan("tóm tắt", categories, budgets)

    private fun tx(id: Long, category: Long, note: String) =
        Transaction(id = id, profileId = P, timestamp = 0, amount = -50_000, walletId = 1, categoryId = category, note = note)

    private companion object {
        const val P = 1L
    }
}
