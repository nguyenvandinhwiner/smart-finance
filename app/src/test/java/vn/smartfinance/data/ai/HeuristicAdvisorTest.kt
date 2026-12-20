package vn.smartfinance.data.ai

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.data.ai.providers.LocalHeuristicAiProvider
import vn.smartfinance.domain.ai.advice.AdviceInput
import vn.smartfinance.domain.ai.advice.CategoryStat
import vn.smartfinance.domain.ai.advice.NoteSample
import vn.smartfinance.domain.model.CategoryKind

class HeuristicAdvisorTest {
    @Test fun `ghi chu lap lai khop danh muc mau chua co thi goi y tach thanh danh muc con`() = runTest {
        val input = AdviceInput(
            3, 0, 3_000_000,
            listOf(
                CategoryStat("Thiết Yếu", null, CategoryKind.EXPENSE, 1_000_000, 3_000_000, 30,
                    null, listOf(NoteSample("Cafe Highlands", 3), NoteSample("đổ xăng", 2), NoteSample("grab về nhà", 2))),
                CategoryStat("Đi Lại", "Thiết Yếu", CategoryKind.EXPENSE, 2_000_000, 0, 10, null, emptyList()),
            ),
        )
        val plan = (LocalHeuristicAiProvider().advise(input, null) as AppResult.Success).data
        val idea = plan.categories.single() // "Đi Lại" đã có ⇒ không gợi ý lại
        assertEquals("Ăn Uống", idea.name)
        assertEquals("Thiết Yếu", idea.parent)
        assertEquals("Thiết Yếu", idea.source)
        assertTrue(idea.keywords.isNotEmpty())
        assertEquals(listOf("Thiết Yếu"), plan.budgets.map { it.category })
    }
}
