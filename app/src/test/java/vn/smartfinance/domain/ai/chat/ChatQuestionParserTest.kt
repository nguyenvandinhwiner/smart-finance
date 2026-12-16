package vn.smartfinance.domain.ai.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChatQuestionParserTest {
    private val categories = listOf("Ăn Uống", "Công Việc", "Lương", "Đi Lại & Xăng Xe")
    private val people = listOf("Toàn", "Quyết")

    private fun parse(q: String) = ChatQuestionParser.parse(q, categories, people)

    @Test fun `spending for a category this month`() {
        val q = parse("Tháng này tôi tiêu hết bao nhiêu cho công việc?")
        assertEquals(ChatMetric.SPENDING, q.metric)
        assertEquals(ChatPeriodKind.THIS_MONTH, q.period.kind)
        assertEquals("Công Việc", q.categoryName)
    }

    @Test fun `debt of a person defaults to all time`() {
        val q = parse("Anh Toàn đang mượn tổng cộng bao nhiêu tiền?")
        assertEquals(ChatMetric.DEBT, q.metric)
        assertEquals("Toàn", q.personName)
        assertEquals(ChatPeriodKind.ALL_TIME, q.period.kind)
    }

    @Test fun `saving rate over the last six months`() {
        val q = parse("Tỷ lệ tiết kiệm 6 tháng qua của tôi là bao nhiêu?")
        assertEquals(ChatMetric.SAVING_RATE, q.metric)
        assertEquals(ChatPeriod(ChatPeriodKind.LAST_N_MONTHS, 6), q.period)
        assertNull(q.categoryName)
    }

    @Test fun `periods and other metrics`() {
        assertEquals(ChatPeriod(ChatPeriodKind.LAST_N_MONTHS, 3), parse("ba tháng gần đây tôi chi bao nhiêu").period)
        assertEquals(ChatPeriod(ChatPeriodKind.LAST_N_MONTHS, 12), parse("mười hai tháng qua thu nhập").period)
        assertEquals(ChatPeriodKind.LAST_MONTH, parse("tháng trước ăn uống hết bao nhiêu").period.kind)
        assertEquals("Ăn Uống", parse("tháng trước ăn uống hết bao nhiêu").categoryName)
        assertEquals(ChatPeriodKind.THIS_YEAR, parse("năm nay tôi chi nhiều nhất vào đâu").period.kind)
        assertEquals(ChatMetric.TOP_SPENDING, parse("năm nay tôi chi nhiều nhất vào đâu").metric)
        assertEquals(ChatMetric.INCOME, parse("tháng này thu nhập bao nhiêu").metric)
        assertEquals(ChatMetric.NET_WORTH, parse("tổng tài sản của tôi").metric)
        assertEquals("Đi Lại & Xăng Xe", parse("tiền xăng xe tháng này").categoryName)
        assertEquals(ChatMetric.UNKNOWN, parse("thời tiết hôm nay thế nào").metric)
    }

    @Test fun `a capitalised first word is not a person`() {
        assertNull(parse("Quyết định chi tiêu tháng này").personName)
    }
}
