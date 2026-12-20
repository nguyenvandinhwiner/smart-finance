package vn.smartfinance.domain.usecase

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.finance.DedupChecker
import vn.smartfinance.domain.finance.DedupKey
import vn.smartfinance.domain.finance.GenericNoteDetector
import vn.smartfinance.domain.finance.TransactionFilters
import vn.smartfinance.domain.finance.TransferContent
import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.domain.model.AppFeature
import vn.smartfinance.domain.model.CapturedTransaction
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.Transaction
import vn.smartfinance.domain.model.TransactionSource
import vn.smartfinance.domain.model.TransactionStatus
import vn.smartfinance.domain.repository.AccountRepository
import vn.smartfinance.domain.repository.CategoryRepository
import vn.smartfinance.domain.repository.FeatureConfigRepository
import vn.smartfinance.domain.repository.ProfileRepository
import vn.smartfinance.domain.repository.TransactionRepository
import javax.inject.Inject
import javax.inject.Singleton

sealed interface CaptureOutcome {
    data class Saved(val transactionId: Long, val pendingNote: Boolean) : CaptureOutcome
    data object Duplicate : CaptureOutcome
    /** Hồ sơ đang dùng đã tắt "Quét tự động". */
    data object Disabled : CaptureOutcome
    data object NoProfile : CaptureOutcome
}

/**
 * Ghi giao dịch thu thập tự động (thông báo/OCR) vào hồ sơ đang dùng.
 * - Chống trùng: cùng ví + cùng số tiền trong ±5 phút ⇒ bỏ qua ([DedupChecker]), trừ khi khoản trước đến từ
 *   cùng nơi phát với nội dung khác (2 khoản cùng số tiền liên tiếp); cùng nội dung ⇒ trùng `dedupHash` (D104).
 * - Ví: tài khoản có tên chứa tên ngân hàng (vd "MBBank"), nếu không có thì "Tiền Thẻ", rồi ví đầu tiên.
 * - Danh mục tạm: "Khác" (chi) / "Thu Nhập Khác" (thu); lời nhắn chung chung ⇒ `PENDING_NOTE`.
 * Mutex đảm bảo 2 thông báo cùng lúc (app + SMS) không lọt qua kiểm tra trùng.
 */
@Singleton
class CaptureTransactionUseCase @Inject constructor(
    private val profiles: ProfileRepository,
    private val features: FeatureConfigRepository,
    private val accounts: AccountRepository,
    private val categories: CategoryRepository,
    private val transactions: TransactionRepository,
) {
    private val mutex = Mutex()

    /** Giao dịch vừa ghi gần đây kèm nơi phát + nội dung (chỉ trong bộ nhớ, dùng trong cửa sổ ±5 phút). */
    private data class Recent(val profileId: Long, val origin: String?, val key: DedupKey, val content: String?)

    private val recent = ArrayDeque<Recent>()

    private fun remember(item: Recent) {
        recent.addLast(item)
        while (recent.size > MAX_RECENT) recent.removeFirst()
    }

    /**
     * [userInitiated]: người dùng tự bấm (vd quét ảnh trong ngày/tuần) ⇒ ghi kể cả khi công tắc Quét tự động đang tắt.
     */
    suspend operator fun invoke(captured: CapturedTransaction, userInitiated: Boolean = false): AppResult<CaptureOutcome> = mutex.withLock {
        if (captured.amount == 0L) return AppResult.Failure(AppError.Validation("Số tiền bằng 0"))
        val profileId = profiles.observeActiveProfileId().first() ?: return AppResult.Success(CaptureOutcome.NoProfile)
        if (!userInitiated && features.observeFeatures(profileId).first()[AppFeature.BANK_NOTIFICATION_SCAN] != true) {
            return AppResult.Success(CaptureOutcome.Disabled)
        }
        val wallet = pickWallet(accounts.observeAccounts(profileId).first(), captured.bankId, captured.bankName)
            ?: return AppResult.Failure(AppError.Validation("Hồ sơ chưa có ví"))
        val key = DedupKey(captured.timestamp, captured.amount, wallet.id)
        when (val dup = isDuplicate(profileId, key, captured)) {
            is AppResult.Failure -> return dup
            is AppResult.Success -> if (dup.data) return AppResult.Success(CaptureOutcome.Duplicate)
        }
        val categoryId = when (val r = fallbackCategory(profileId, income = captured.amount > 0)) {
            is AppResult.Success -> r.data
            is AppResult.Failure -> return r
        }
        val pending = GenericNoteDetector.isGeneric(captured.message, captured.counterparty)
        val transaction = Transaction(
            profileId = profileId, timestamp = captured.timestamp, amount = captured.amount, walletId = wallet.id,
            categoryId = categoryId, note = composeNote(captured),
            status = if (pending) TransactionStatus.PENDING_NOTE else TransactionStatus.CONFIRMED,
            source = captured.source,
            dedupHash = captured.fingerprint?.let { DedupChecker.contentHash(profileId, captured.source, it) }
                ?: DedupChecker.hash(profileId, key, captured.source),
        )
        when (val r = transactions.add(transaction)) {
            is AppResult.Success -> {
                remember(Recent(profileId, captured.origin, key, transaction.note))
                AppResult.Success(CaptureOutcome.Saved(r.data, pending))
            }
            is AppResult.Failure -> if (r.error == AppError.Duplicate) AppResult.Success(CaptureOutcome.Duplicate) else r
        }
    }

    /**
     * Trùng = cùng số tiền, gần thời gian (ảnh biên lai: mọi ví ±15 phút, D107; nguồn khác: cùng ví ±5 phút, D20/D104)
     * VÀ cùng nội dung chuyển khoản/người nhận (D108): khoản tự động trước đó có nội dung khác rõ ràng ⇒ là khoản khác.
     */
    private suspend fun isDuplicate(profileId: Long, key: DedupKey, captured: CapturedTransaction): AppResult<Boolean> {
        val ocr = captured.source == TransactionSource.OCR
        val window = if (ocr) DedupChecker.OCR_WINDOW_MILLIS else WINDOW
        val content = composeNote(captured)
        val nearby = when (val r = transactions.nearbyForDedup(profileId, key.timestamp - window, key.timestamp + window)) {
            is AppResult.Success -> r.data.filterNot { contentDiffers(it.source, it.note, content) }.map { it.key }
            is AppResult.Failure -> return r
        }
        val sameOrigin = recent
            .filter { it.profileId == profileId && it.origin != null && it.origin == captured.origin }
            .filterNot { TransferContent.differs(it.content, content) }
            .map { it.key }
        return AppResult.Success(DedupChecker.isNearDuplicate(key, nearby, sameOrigin, anyWallet = ocr, window = window))
    }

    private suspend fun fallbackCategory(profileId: Long, income: Boolean): AppResult<Long> {
        val kind = if (income) CategoryKind.INCOME else CategoryKind.EXPENSE
        val name = if (income) INCOME_FALLBACK else EXPENSE_FALLBACK
        val all = categories.observeCategories(profileId, includeHidden = true).first().filter { it.kind == kind }
        val found = all.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: all.firstOrNull { it.parentId == null }
        return found?.let { AppResult.Success(it.id) } ?: categories.save(
            Category(profileId = profileId, name = name, kind = kind, color = "#95A5A6", icon = "more_horiz"),
        )
    }

    companion object {
        const val EXPENSE_FALLBACK = "Khác"
        const val INCOME_FALLBACK = "Thu Nhập Khác"
        const val CARD_WALLET = "Tiền Thẻ"
        private const val WINDOW = DedupChecker.WINDOW_MILLIS
        private const val MAX_RECENT = 50
        private val AUTOMATIC = setOf(TransactionSource.NOTIFICATION, TransactionSource.OCR)

        /**
         * Chỉ so nội dung với khoản tự động (thông báo/ảnh — cùng viết từ chữ của ngân hàng). Khoản nhập tay mang ghi chú
         * người dùng tự đặt nên không so được ⇒ vẫn chặn theo số tiền + thời gian như trước.
         */
        fun contentDiffers(existingSource: TransactionSource, existingNote: String?, content: String?): Boolean =
            existingSource in AUTOMATIC && TransferContent.differs(existingNote, content)

        fun pickWallet(all: List<Account>, bankId: String?, bankName: String?): Account? {
            val usable = all.filter { !it.archived && it.type != AccountType.DEBT_BOOK }
            val keys = listOfNotNull(bankName, bankId).map(::compact).filter { it.length >= 2 }
            return usable.firstOrNull { account -> keys.any { compact(account.name).contains(it) } }
                ?: usable.firstOrNull { it.name.equals(CARD_WALLET, ignoreCase = true) }
                ?: usable.firstOrNull { it.type == AccountType.WALLET }
                ?: usable.firstOrNull()
        }

        /** "Lời nhắn — Người gửi/nhận"; null nếu không có gì. */
        fun composeNote(captured: CapturedTransaction): String? =
            listOfNotNull(captured.message, captured.counterparty?.let { "— $it" })
                .joinToString(" ").trim().takeIf(String::isNotEmpty)

        private fun compact(text: String) = TransactionFilters.normalize(text).filter(Char::isLetterOrDigit)
    }
}
