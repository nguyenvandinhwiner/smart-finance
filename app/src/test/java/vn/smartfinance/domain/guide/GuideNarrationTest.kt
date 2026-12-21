package vn.smartfinance.domain.guide

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GuideNarrationTest {

    @Test
    fun forSpeech_readsShorthandMoneyAndSymbols() {
        assertEquals("ăn phở 45 nghìn, lương 1,5 triệu", GuideNarration.forSpeech("ăn phở 45k, lương 1,5tr"))
        assertEquals("lãi 6,5 phần trăm", GuideNarration.forSpeech("lãi 6,5%"))
        assertEquals("Cài đặt, Tuỳ chỉnh", GuideNarration.forSpeech("Cài đặt › Tuỳ chỉnh"))
        assertEquals("Thống kê Thu, Chi", GuideNarration.forSpeech("Thống kê Thu – Chi"))
        assertEquals("Trợ lý Ây Ai, dán mã A P I", GuideNarration.forSpeech("Trợ lý AI, dán API Key"))
    }

    @Test
    fun forSpeech_leavesVietnameseWordsAlone() {
        // "k" trước chữ có dấu (kỳ, kể) không phải viết tắt nghìn; "AI" bên trong từ khác không đổi.
        assertEquals("gửi 6 kỳ hạn, kể cả MAIL", GuideNarration.forSpeech("gửi 6 kỳ hạn, kể cả MAIL"))
        assertEquals("a b", GuideNarration.forSpeech("  a   b "))
    }

    @Test
    fun utterances_coverIntroEveryStepAndTipInOrder() {
        val section = GuideSection("x", "Tiêu đề", "Tóm tắt.", listOf("Một", "Hai"), tip = "Mẹo")
        val list = GuideNarration.utterances(section)
        assertEquals(listOf(GuidePart.Intro, GuidePart.Step(0), GuidePart.Step(1), GuidePart.Tip), list.map { it.part })
        assertEquals("Tiêu đề. Tóm tắt.", list[0].text)
        assertEquals("Bước 2. Hai", list[2].text)
        assertEquals("Mẹo nhỏ. Mẹo", list[3].text)
        assertTrue(list.all { it.sectionId == "x" })
    }

    @Test
    fun guideContent_isWellFormed() {
        val sections = UserGuide.sections
        assertEquals("id mục phải khác nhau", sections.size, sections.map { it.id }.toSet().size)
        sections.forEach { s ->
            assertTrue(s.title.isNotBlank() && s.summary.isNotBlank() && s.steps.isNotEmpty())
        }
        val all = GuideNarration.all()
        assertEquals("id câu đọc phải khác nhau (dùng làm utteranceId)", all.size, all.map { it.id }.toSet().size)
        // Bộ đọc giới hạn ~4000 kí tự mỗi câu; giữ ngắn để tô sáng theo từng bước.
        assertTrue(all.all { it.text.length < 400 })
        assertFalse(all.any { it.text.contains('›') || it.text.contains('–') })
        assertNotNull(UserGuide.section("capture"))
    }
}
