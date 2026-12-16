package vn.smartfinance.data.ai

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.data.ai.providers.LocalHeuristicAiProvider
import vn.smartfinance.domain.ai.AiCategorization
import vn.smartfinance.domain.ai.AiCategoryOption
import vn.smartfinance.domain.ai.AiContext
import vn.smartfinance.domain.ai.AiDraftEntry
import vn.smartfinance.domain.ai.CategorizeInput
import vn.smartfinance.domain.ai.LabeledNote
import vn.smartfinance.domain.ai.WalletHint
import vn.smartfinance.domain.model.CategoryKind

class LocalHeuristicAiProviderTest {
    private val provider = LocalHeuristicAiProvider()
    private val context = AiContext(
        categories = listOf(
            AiCategoryOption("Ăn Uống", CategoryKind.EXPENSE), AiCategoryOption("Đi Lại", CategoryKind.EXPENSE),
            AiCategoryOption("Giải Trí", CategoryKind.EXPENSE), AiCategoryOption("Khác", CategoryKind.EXPENSE),
            AiCategoryOption("Lương", CategoryKind.INCOME), AiCategoryOption("Thu Nhập Khác", CategoryKind.INCOME),
            AiCategoryOption("Cho Vay", CategoryKind.LEND), AiCategoryOption("Thu Nợ", CategoryKind.COLLECT_DEBT),
            AiCategoryOption("Đi Vay", CategoryKind.BORROW), AiCategoryOption("Trả Nợ", CategoryKind.REPAY_DEBT),
        ),
        knownPeople = listOf("Quyết"),
        examples = listOf(LabeledNote("Cầu lông sân Tân Bình", "Giải Trí", null), LabeledNote("cầu lông cuối tuần", "Giải Trí", null)),
    )

    private suspend fun parse(text: String): List<AiDraftEntry> =
        (provider.parseEntries(text, context, null) as AppResult.Success).data

    private suspend fun categorize(text: String, counterparty: String? = null, income: Boolean = false): AiCategorization =
        (provider.categorize(CategorizeInput(text, counterparty, income), context, null) as AppResult.Success).data

    @Test fun `splits the multi transaction example sentence`() = runTest {
        val entries = parse("Mời Quyết ăn chè 28k, cho anh Toàn mượn 500k mua trà xin nước cất chuyển thẻ")
        assertEquals(2, entries.size)
        val (treat, loan) = entries
        assertEquals(28_000L, treat.amount)
        assertEquals(CategoryKind.EXPENSE, treat.kind)
        assertEquals("Ăn Uống", treat.categoryName)
        assertEquals("Quyết", treat.personName)
        assertEquals("Mời Quyết ăn chè", treat.note)
        assertEquals(500_000L, loan.amount)
        assertEquals(CategoryKind.LEND, loan.kind)
        assertEquals("Cho Vay", loan.categoryName)
        assertEquals("Toàn", loan.personName)
        assertEquals(WalletHint.CARD, loan.wallet)
        assertEquals("Cho anh Toàn mượn mua trà xin nước cất", loan.note)
    }

    @Test fun `reads Vietnamese amount shorthands`() = runTest {
        val amounts = parse("đổ xăng 80k; tiền nhà 1tr2; phở 45.000đ và cà phê 2 củ").map { it.amount }
        assertEquals(listOf(80_000L, 1_200_000L, 45_000L, 2_000_000L), amounts)
    }

    @Test fun `detects income and debt directions`() = runTest {
        val kinds = parse("nhận lương 15tr, Nam trả nợ cho mình 200k, mượn của chị Lan 1tr, trả nợ anh Bình 300k").map { it.kind }
        assertEquals(listOf(CategoryKind.INCOME, CategoryKind.COLLECT_DEBT, CategoryKind.BORROW, CategoryKind.REPAY_DEBT), kinds)
    }

    @Test fun `segment without amount is merged into previous one`() = runTest {
        val entries = parse("ăn trưa 50k, với đồng nghiệp")
        assertEquals(1, entries.size)
        assertTrue(entries.single().note.orEmpty().contains("đồng nghiệp"))
    }

    @Test fun `keywords classify bank notifications`() = runTest {
        assertEquals("Ăn Uống", categorize("Thanh toan BANH MI HUYNH HOA").categoryName)
        assertEquals("Đi Lại", categorize("Thanh toan ve xe", "FUTABUSLINES").categoryName)
        assertEquals("Lương", categorize("Luong thang 11", income = true).categoryName)
    }

    @Test fun `learns categories from the user's own history`() = runTest {
        assertEquals("Giải Trí", categorize("cau long toi thu 5").categoryName)
    }

    @Test fun `generic message is flagged and known person attached`() = runTest {
        val result = categorize("QUYET chuyen tien")
        assertTrue(result.tooGeneric)
        assertEquals("Quyết", result.personName)
        assertNull(categorize("chuyen tien").categoryName)
    }
}
