package vn.smartfinance.data.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.data.ai.providers.CUT_OFF
import vn.smartfinance.data.ai.providers.ClaudeAiProvider
import vn.smartfinance.data.ai.providers.CloudPrompts
import vn.smartfinance.data.ai.providers.GeminiAiProvider
import vn.smartfinance.domain.ai.AiCategoryOption
import vn.smartfinance.domain.ai.AiContext
import vn.smartfinance.domain.ai.AiProviderSettings
import vn.smartfinance.domain.ai.WalletHint
import vn.smartfinance.domain.model.CategoryKind

class CloudResponseTest {
    private val context = AiContext(listOf(AiCategoryOption("Ăn Uống", CategoryKind.EXPENSE), AiCategoryOption("Cho Vay", CategoryKind.LEND)))

    @Test fun `gemini text parts are joined`() {
        val body = """{"candidates":[{"content":{"parts":[{"text":"{\"entries\":"},{"text":"[]}"}]}}]}"""
        assertEquals("""{"entries":[]}""", (GeminiAiProvider.extractText(body) as AppResult.Success).data)
        assertTrue(GeminiAiProvider.extractText("""{"promptFeedback":{"blockReason":"SAFETY"}}""") is AppResult.Failure)
    }

    @Test fun `claude refusal is a failure so the orchestrator falls back`() {
        val ok = """{"stop_reason":"end_turn","content":[{"type":"text","text":"{}"}]}"""
        assertEquals("{}", (ClaudeAiProvider.extractText(ok) as AppResult.Success).data)
        assertTrue(ClaudeAiProvider.extractText("""{"stop_reason":"refusal","content":[]}""") is AppResult.Failure)
    }

    @Test fun `phan hoi bi cat vi het token bao loi ro rang thay vi JSON do dang`() {
        val gemini = """{"candidates":[{"content":{"parts":[{"text":"{\"summary\":\"ab"}]},"finishReason":"MAX_TOKENS"}]}"""
        val geminiError = GeminiAiProvider.extractText(gemini) as AppResult.Failure
        assertEquals(AppError.Validation(CUT_OFF), geminiError.error)
        val claude = """{"stop_reason":"max_tokens","content":[{"type":"text","text":"{\"summary"}]}"""
        assertEquals(AppError.Validation(CUT_OFF), (ClaudeAiProvider.extractText(claude) as AppResult.Failure).error)
    }

    @Test fun `kiem tra ket noi gom ca model nhanh va model phan tich`() {
        assertEquals(listOf("a", "b"), AiProviderSettings(fastModel = "a", smartModel = "b").models())
        assertEquals(listOf("a"), AiProviderSettings(fastModel = "a", smartModel = "a").models())
    }

    @Test fun `entries are validated against the profile categories`() {
        val json = """{"entries":[
            {"amount":28000,"direction":"expense","category":"an uong","note":"Mời ăn chè","person":"","wallet":"none"},
            {"amount":500000,"direction":"lend","category":"Cho Vay","note":"","person":"[PERSON_1]","wallet":"card"},
            {"amount":-5,"direction":"expense","category":"Ăn Uống","note":"x","person":"","wallet":"none"},
            {"amount":1000,"direction":"expense","category":"Không Có","note":"y","person":"","wallet":"cash"}]}"""
        val entries = (CloudPrompts.readEntries(json, context) as AppResult.Success).data
        assertEquals(3, entries.size)
        assertEquals("Ăn Uống", entries[0].categoryName)
        assertNull(entries[0].personName)
        assertEquals(CategoryKind.LEND, entries[1].kind)
        assertEquals(WalletHint.CARD, entries[1].wallet)
        assertNull("danh mục lạ bị bỏ, để resolver dùng dự phòng", entries[2].categoryName)
    }

    @Test fun `malformed json is a failure not a crash`() {
        assertTrue(CloudPrompts.readCategorization("not json", context) is AppResult.Failure)
    }
}
