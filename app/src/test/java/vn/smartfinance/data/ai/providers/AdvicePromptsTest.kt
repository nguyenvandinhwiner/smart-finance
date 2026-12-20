package vn.smartfinance.data.ai.providers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.ai.advice.AdviceInput
import vn.smartfinance.domain.ai.advice.CategoryStat
import vn.smartfinance.domain.ai.advice.NoteSample
import vn.smartfinance.domain.model.CategoryKind

class AdvicePromptsTest {
    @Test fun `doc phan hoi JSON ke ca khi bi boc code fence`() {
        val text = "```json\n{\"summary\":\"**Ổn**\",\"categories\":[{\"parent\":\"Thiết Yếu\",\"name\":\"Cà Phê\",\"source\":\"Thiết Yếu › Ăn Uống\"," +
            "\"keywords\":[\"cafe\"],\"reason\":\"nhiều\"}],\"budgets\":[{\"category\":\"Thiết Yếu\",\"limit\":2000000,\"reason\":\"vừa\"}],\"extra\":1}\n```"
        val plan = (AdvicePrompts.read(text) as AppResult.Success).data
        assertEquals("Ổn", plan.summary)
        assertEquals("Cà Phê", plan.categories.single().name)
        assertEquals(listOf("cafe"), plan.categories.single().keywords)
        assertEquals(2_000_000L, plan.budgets.single().limit)
    }

    @Test fun `phan hoi sai dinh dang thi bao loi de chuyen provider khac`() {
        assertTrue(AdvicePrompts.read("không phải JSON") is AppResult.Failure)
    }

    @Test fun `noi dung gui di chi gom nhan danh muc, so tong hop va ghi chu mau`() {
        val input = AdviceInput(
            3, 10_000_000, 4_000_000,
            listOf(CategoryStat("Ăn Uống", "Thiết Yếu", CategoryKind.EXPENSE, 2_000_000, 0, 40, null, listOf(NoteSample("cà phê", 12)))),
        )
        val user = AdvicePrompts.user(input)
        assertTrue(user.contains("- Thiết Yếu › Ăn Uống | chi | 2000000 | - | 40 | chưa đặt"))
        assertTrue(user.contains("cà phê (12)"))
        assertFalse(user.contains("null"))
    }
}
