package vn.smartfinance.domain.ai

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.Assert.assertNull
import vn.smartfinance.domain.ai.advice.AdviceInput
import vn.smartfinance.domain.ai.advice.AdvicePlan
import vn.smartfinance.domain.ai.advice.CategoryIdea
import vn.smartfinance.domain.ai.advice.CategoryStat
import vn.smartfinance.domain.ai.advice.NoteSample
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.model.CategoryKind

class AiOrchestratorTest {
    private val context = AiContext(
        categories = listOf(AiCategoryOption("Ăn Uống", CategoryKind.EXPENSE), AiCategoryOption("Cho Vay", CategoryKind.LEND)),
        knownPeople = listOf("Toàn"),
        examples = listOf(LabeledNote("bánh mì", "Ăn Uống", null)),
    )
    private val settings = FakeSettings()
    private val gemini = FakeProvider(AiProviderId.GEMINI)
    private val claude = FakeProvider(AiProviderId.CLAUDE)
    private val local = FakeProvider(AiProviderId.LOCAL_HEURISTIC, network = false)
    private var now = 1_000_000L
    private val orchestrator = AiOrchestrator(setOf(gemini, claude, local), settings) { now }

    @Test fun `without any key only the offline provider runs`() = runTest {
        val result = orchestrator.parseEntries(P, "ăn phở 45k", context)
        assertEquals(AiProviderId.LOCAL_HEURISTIC, result.provider)
        assertEquals(0, gemini.calls)
        assertEquals(0, claude.calls)
    }

    @Test fun `429 from Gemini falls back to offline and is skipped during cooldown`() = runTest {
        settings.withKey(AiProviderId.GEMINI)
        gemini.result = AppResult.Failure(AppError.Network(429))

        val first = orchestrator.parseEntries(P, "ăn phở 45k", context)
        assertEquals(AiProviderId.LOCAL_HEURISTIC, first.provider)
        assertEquals(1, gemini.calls)

        now += 30_000
        val second = orchestrator.parseEntries(P, "ăn phở 45k", context)
        assertEquals(AiProviderId.LOCAL_HEURISTIC, second.provider)
        assertEquals("cooldown: Gemini không bị gọi lại", 1, gemini.calls)

        now += AiOrchestrator.COOLDOWN_MILLIS
        gemini.result = AppResult.Success(listOf(sample("Toàn")))
        val third = orchestrator.parseEntries(P, "ăn phở 45k", context)
        assertEquals(AiProviderId.GEMINI, third.provider)
        assertEquals(2, gemini.calls)
    }

    @Test fun `429 from Gemini tries Claude before offline`() = runTest {
        settings.withKey(AiProviderId.GEMINI)
        settings.withKey(AiProviderId.CLAUDE)
        gemini.result = AppResult.Failure(AppError.Network(429))
        val result = orchestrator.parseEntries(P, "ăn phở 45k", context)
        assertEquals(AiProviderId.CLAUDE, result.provider)
    }

    @Test fun `Claude mode calls Claude first`() = runTest {
        settings.withKey(AiProviderId.GEMINI)
        settings.withKey(AiProviderId.CLAUDE)
        settings.state.value = settings.state.value.copy(mode = AiMode.CLAUDE)
        assertEquals(AiProviderId.CLAUDE, orchestrator.parseEntries(P, "x 10k", context).provider)
        assertEquals(0, gemini.calls)
    }

    @Test fun `exception and network errors never escape`() = runTest {
        settings.withKey(AiProviderId.GEMINI)
        gemini.throwError = true
        val result = orchestrator.categorize(P, CategorizeInput("tra sua", null, income = false), context)
        assertEquals(AiProviderId.LOCAL_HEURISTIC, result.provider)
    }

    @Test fun `cloud receives masked text and no history, answer is restored`() = runTest {
        settings.withKey(AiProviderId.GEMINI)
        gemini.result = AppResult.Success(listOf(sample("[PERSON_1]")))
        val result = orchestrator.parseEntries(P, "cho anh Toàn mượn 500k, STK 0123456789", context)

        val sent = gemini.lastText.orEmpty()
        assertFalse(sent.contains("Toàn"))
        assertFalse(sent.contains("0123456789"))
        assertTrue(sent.contains("500k"))
        assertTrue(gemini.lastContext?.examples.orEmpty().isEmpty())
        assertTrue(gemini.lastContext?.knownPeople.orEmpty().isEmpty())
        assertEquals("Toàn", result.value.single().personName)
    }

    @Test fun `person-like counterparty is masked but merchant name is kept`() = runTest {
        settings.withKey(AiProviderId.GEMINI)
        gemini.categorization = AppResult.Success(AiCategorization("Ăn Uống", null, null, false))
        orchestrator.categorize(P, CategorizeInput("chuyen tien", "NGUYEN VAN A", false), context)
        assertFalse(gemini.lastCounterparty.orEmpty().contains("NGUYEN"))
        orchestrator.categorize(P, CategorizeInput("ve xe", "FUTABUSLINES", false), context)
        assertEquals("FUTABUSLINES", gemini.lastCounterparty)
    }

    @Test fun `advice input is masked before reaching the cloud and names come back`() = runTest {
        settings.withKey(AiProviderId.GEMINI)
        gemini.adviceResult = AppResult.Success(
            AdvicePlan("ok", listOf(CategoryIdea("[PERSON_1]", "Quà [PERSON_1]", "", emptyList(), "tặng [PERSON_1]")), emptyList()),
        )
        val input = AdviceInput(3, 0, 1_000_000, listOf(stat("Biếu Tặng", listOf(NoteSample("mua quà cho Toàn", 4), NoteSample("chuyen khoan 0901234567", 2)))))
        val result = orchestrator.advise(P, input, listOf("Toàn"))
        assertEquals(AiProviderId.GEMINI, result.provider)
        val sent = gemini.lastAdvice?.categories?.flatMap { it.notes }?.joinToString { it.text }.orEmpty()
        assertFalse(sent, sent.contains("Toàn") || sent.contains("0901234567"))
        assertEquals("Quà Toàn", result.value.categories.single().name)
        assertEquals("tặng Toàn", result.value.categories.single().reason)
    }

    @Test fun `advice cloud failure falls back to offline rules and reports why`() = runTest {
        settings.withKey(AiProviderId.GEMINI)
        gemini.adviceResult = AppResult.Failure(AppError.Network(403))
        val result = orchestrator.advise(P, AdviceInput(3, 0, 0, emptyList()), emptyList())
        assertEquals(AiProviderId.LOCAL_HEURISTIC, result.provider)
        assertEquals("offline", result.value.summary)
        assertEquals(AppError.Network(403), result.cloudError)
        val plain = AiOrchestrator(setOf(local), FakeSettings()) { now }.advise(P, AdviceInput(3, 0, 0, emptyList()), emptyList())
        assertNull(plain.cloudError)
    }

    private fun stat(name: String, notes: List<NoteSample>) =
        CategoryStat(name, null, CategoryKind.EXPENSE, 500_000, 500_000, 6, null, notes)

    private fun sample(person: String) = AiDraftEntry(500_000, CategoryKind.LEND, "Cho Vay", "mua trà", person, null)

    private class FakeProvider(override val id: AiProviderId, network: Boolean = true) : AiProvider {
        override val requiresNetwork = network
        var calls = 0
        var throwError = false
        var result: AppResult<List<AiDraftEntry>> = AppResult.Success(emptyList())
        var categorization: AppResult<AiCategorization> = AppResult.Success(AiCategorization(null, null, null, false))
        var lastText: String? = null
        var lastCounterparty: String? = null
        var lastContext: AiContext? = null

        override suspend fun categorize(input: CategorizeInput, context: AiContext, endpoint: AiEndpoint?): AppResult<AiCategorization> {
            calls++
            if (throwError) throw IllegalStateException("boom")
            lastText = input.text
            lastCounterparty = input.counterparty
            return categorization
        }

        override suspend fun parseEntries(text: String, context: AiContext, endpoint: AiEndpoint?): AppResult<List<AiDraftEntry>> {
            calls++
            if (throwError) throw IllegalStateException("boom")
            lastText = text
            lastContext = context
            return result
        }

        var adviceResult: AppResult<AdvicePlan> = AppResult.Success(AdvicePlan("cloud", emptyList(), emptyList()))
        var lastAdvice: AdviceInput? = null

        override suspend fun advise(input: AdviceInput, endpoint: AiEndpoint?): AppResult<AdvicePlan> {
            calls++
            lastAdvice = input
            return if (requiresNetwork) adviceResult else AppResult.Success(AdvicePlan("offline", emptyList(), emptyList()))
        }

        override suspend fun ping(endpoint: AiEndpoint): AppResult<Unit> = AppResult.Success(Unit)
    }

    private class FakeSettings : AiSettingsRepository {
        val state = MutableStateFlow(AiSettings())
        private val keys = mutableMapOf<AiProviderId, String>()

        fun withKey(provider: AiProviderId) {
            keys[provider] = "test-key-${provider.name}"
            state.value = when (provider) {
                AiProviderId.GEMINI -> state.value.copy(gemini = state.value.gemini.copy(hasKey = true))
                AiProviderId.CLAUDE -> state.value.copy(claude = state.value.claude.copy(hasKey = true))
                AiProviderId.LOCAL_HEURISTIC -> state.value
            }
        }

        override fun observe(profileId: Long): Flow<AiSettings> = state
        override suspend fun setMode(profileId: Long, mode: AiMode) = AppResult.Success(Unit)
        override suspend fun saveProvider(profileId: Long, provider: AiProviderId, settings: AiProviderSettings) = AppResult.Success(Unit)
        override suspend fun saveApiKey(profileId: Long, provider: AiProviderId, apiKey: String) = AppResult.Success(Unit)
        override suspend fun clearApiKey(profileId: Long, provider: AiProviderId) = AppResult.Success(Unit)
        override suspend fun apiKey(profileId: Long, provider: AiProviderId): String? = keys[provider]
    }

    private companion object {
        const val P = 1L
    }
}
