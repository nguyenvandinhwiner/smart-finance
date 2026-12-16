package vn.smartfinance.data.ai.providers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.ai.AiCategoryOption
import vn.smartfinance.domain.ai.AiContext
import vn.smartfinance.domain.ai.chat.ChatMetric
import vn.smartfinance.domain.ai.chat.ChatPeriod
import vn.smartfinance.domain.ai.chat.ChatPeriodKind
import vn.smartfinance.domain.ai.chat.ChatQuery
import vn.smartfinance.domain.model.CategoryKind

class ChatPromptsTest {
    private val context = AiContext(categories = listOf(AiCategoryOption("Công Việc", CategoryKind.EXPENSE)), knownPeople = emptyList())

    @Test fun `reads a valid plan and keeps only known categories`() {
        val ok = ChatPrompts.readPlan("""{"metric":"spending","period":"last_n_months","months":99,"category":"công việc","person":""}""", context)
        assertEquals(AppResult.Success(ChatQuery(ChatMetric.SPENDING, ChatPeriod(ChatPeriodKind.LAST_N_MONTHS, ChatPeriod.MAX_MONTHS), "Công Việc", null)), ok)
        val unknownCategory = ChatPrompts.readPlan("""{"metric":"debt","period":"all_time","months":0,"category":"Bitcoin","person":"[PERSON_1]"}""", context)
        val q = (unknownCategory as AppResult.Success).data
        assertNull(q.categoryName)
        assertEquals("[PERSON_1]", q.personName)
    }

    @Test fun `unknown enums fall back and broken json fails`() {
        val q = (ChatPrompts.readPlan("""{"metric":"weather","period":"forever","months":0,"category":"","person":""}""", context) as AppResult.Success).data
        assertEquals(ChatMetric.UNKNOWN, q.metric)
        assertEquals(ChatPeriodKind.THIS_MONTH, q.period.kind)
        assertTrue(ChatPrompts.readPlan("not json", context) is AppResult.Failure)
        assertEquals("Tổng chi", ChatPrompts.cleanAnswer("  **Tổng chi**  "))
    }
}
