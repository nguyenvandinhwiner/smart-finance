package vn.smartfinance.domain.usecase

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.ai.AiCategoryOption
import vn.smartfinance.domain.ai.AiContext
import vn.smartfinance.domain.ai.AiEntryResolver
import vn.smartfinance.domain.ai.AiOrchestrator
import vn.smartfinance.domain.ai.AiProviderId
import vn.smartfinance.domain.ai.CategorizeInput
import vn.smartfinance.domain.ai.LabeledNote
import vn.smartfinance.domain.ai.ResolvedEntry
import vn.smartfinance.domain.finance.GenericNoteDetector
import vn.smartfinance.domain.finance.TransactionFilters
import vn.smartfinance.domain.model.CapturedTransaction
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.TransactionStatus
import vn.smartfinance.domain.repository.AccountRepository
import vn.smartfinance.domain.repository.CategoryRepository
import vn.smartfinance.domain.repository.ProfileRepository
import vn.smartfinance.domain.repository.TransactionRepository
import javax.inject.Inject

/** Đọc phần tử đầu của Flow; lỗi đọc DB ⇒ rỗng (AI vẫn chạy với ngữ cảnh ít hơn). */
internal suspend fun <T> Flow<List<T>>.firstOrEmpty(): List<T> = try {
    firstOrNull().orEmpty()
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    emptyList()
}

/** Ngữ cảnh cho AI: danh mục, người quen (`__person__`), ghi chú đã gán danh mục trong 180 ngày (chỉ dùng offline). */
class BuildAiContextUseCase @Inject constructor(
    private val categories: CategoryRepository,
    private val transactions: TransactionRepository,
) {
    suspend operator fun invoke(profileId: Long, now: Long = System.currentTimeMillis()): AiContext {
        val cats = categories.observeCategories(profileId).firstOrEmpty()
        val history = transactions.observeTransactions(profileId, now - HISTORY_MILLIS, now + 1).firstOrEmpty()
        val debts = transactions.observeDebtTransactions(profileId).firstOrEmpty()
        val names = cats.associate { it.id to it.name }
        return AiContext(
            categories = cats.filter { it.kind != CategoryKind.ADJUSTMENT && !AiEntryResolver.isDebtGroup(it, cats) }.map { AiCategoryOption(it.name, it.kind) }
                .distinctBy { it.name to it.kind },
            knownPeople = (debts + history).mapNotNull { it.personName?.trim()?.takeIf(String::isNotEmpty) }
                .distinctBy(TransactionFilters::normalize).take(MAX_PEOPLE),
            examples = history.asSequence()
                .filter { it.status == TransactionStatus.CONFIRMED && !it.note.isNullOrBlank() && !GenericNoteDetector.isGeneric(it.note) }
                .sortedByDescending { it.timestamp }
                .mapNotNull { tx -> names[tx.categoryId]?.let { LabeledNote(tx.note.orEmpty(), it, tx.personName) } }
                .take(MAX_EXAMPLES).toList(),
        )
    }

    private companion object {
        const val HISTORY_MILLIS = 180L * 24 * 60 * 60 * 1000
        const val MAX_PEOPLE = 200
        const val MAX_EXAMPLES = 500
    }
}

/**
 * Auto-Categorizer cho giao dịch thu thập tự động (Bước 4): chạy SAU khi đã lưu (không giữ khoá chống trùng
 * trong lúc gọi mạng), gán danh mục/người/ghi chú sạch; nội dung chung chung ⇒ `PENDING_NOTE`.
 */
class AutoCategorizeUseCase @Inject constructor(
    private val profiles: ProfileRepository,
    private val categories: CategoryRepository,
    private val transactions: TransactionRepository,
    private val buildContext: BuildAiContextUseCase,
    private val orchestrator: AiOrchestrator,
) {
    suspend fun afterCapture(outcome: AppResult<CaptureOutcome>, captured: CapturedTransaction): AppResult<Unit> {
        val saved = (outcome as? AppResult.Success)?.data as? CaptureOutcome.Saved ?: return AppResult.Success(Unit)
        val profileId = profiles.observeActiveProfileId().first() ?: return AppResult.Success(Unit)
        val tx = when (val r = transactions.get(profileId, saved.transactionId)) {
            is AppResult.Success -> r.data
            is AppResult.Failure -> return r
        }
        val income = captured.amount > 0
        val ai = orchestrator.categorize(profileId, CategorizeInput(captured.message.orEmpty(), captured.counterparty, income), buildContext(profileId)).value
        val kind = if (income) CategoryKind.INCOME else CategoryKind.EXPENSE
        val category = ai.categoryName?.let { name ->
            AiEntryResolver.category(categories.observeCategories(profileId).firstOrEmpty(), name, kind)
                ?.takeIf { TransactionFilters.normalize(it.name) == TransactionFilters.normalize(name) }
        }
        val pending = tx.status == TransactionStatus.PENDING_NOTE || ai.tooGeneric
        val updated = tx.copy(
            categoryId = category?.id ?: tx.categoryId,
            personName = tx.personName ?: ai.personName,
            note = ai.cleanNote?.takeUnless { pending } ?: tx.note,
            status = if (pending) TransactionStatus.PENDING_NOTE else tx.status,
        )
        return if (updated == tx) AppResult.Success(Unit) else transactions.update(updated)
    }
}

data class QuickEntryResult(val entries: List<ResolvedEntry>, val provider: AiProviderId)

/** Thanh nhập AI: câu tự nhiên (gõ hoặc đọc) ⇒ danh sách khoản đã gắn danh mục/ví để xem trước. */
class ParseQuickEntryUseCase @Inject constructor(
    private val accounts: AccountRepository,
    private val categories: CategoryRepository,
    private val buildContext: BuildAiContextUseCase,
    private val orchestrator: AiOrchestrator,
) {
    suspend operator fun invoke(profileId: Long, text: String): AppResult<QuickEntryResult> {
        val input = text.trim()
        if (input.isEmpty()) return AppResult.Failure(AppError.Validation("Hãy nhập hoặc đọc nội dung chi tiêu"))
        if (input.length > MAX_LENGTH) return AppResult.Failure(AppError.Validation("Câu nhập tối đa $MAX_LENGTH ký tự"))
        val result = orchestrator.parseEntries(profileId, input, buildContext(profileId))
        val cats = categories.observeCategories(profileId).firstOrEmpty()
        val wallets = accounts.observeAccounts(profileId).firstOrEmpty()
        val resolved = result.value.mapNotNull { AiEntryResolver.resolve(it, cats, wallets) }
        if (resolved.isEmpty()) return AppResult.Failure(AppError.Validation("Không tìm thấy khoản tiền nào (vd: \"ăn sáng 30k\")"))
        return AppResult.Success(QuickEntryResult(resolved, result.provider))
    }

    companion object {
        const val MAX_LENGTH = 500
    }
}
