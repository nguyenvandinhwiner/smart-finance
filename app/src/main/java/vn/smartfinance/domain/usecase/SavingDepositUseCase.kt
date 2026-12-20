package vn.smartfinance.domain.usecase

import kotlinx.coroutines.flow.first
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.domain.repository.AccountRepository
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

/** Mở sổ tiết kiệm mới; [fromWalletId] khác null ⇒ tiền gửi được trừ từ ví đó (chuyển khoản nội bộ), null ⇒ số dư có sẵn. */
data class NewSaving(
    val profileId: Long,
    val name: String,
    val amount: Long,
    val fromWalletId: Long?,
    val interestRateBps: Int? = null,
    val termMonths: Int? = null,
    val timestamp: Long,
)

/**
 * Gửi tiết kiệm = cặp chuyển khoản nội bộ (−ví, +sổ, loại khỏi báo cáo) như Rút tiết kiệm (D49) nên tổng tài sản
 * không đổi, số dư ví giảm đúng số tiền gửi, Excel 11 cột giữ nguyên (D67).
 */
class SavingDepositUseCase @Inject constructor(
    private val accounts: AccountRepository,
    private val save: SaveTransactionUseCase,
) {
    suspend fun open(request: NewSaving, zone: ZoneId): AppResult<Long> {
        val name = request.name.trim()
        val existing = accounts.observeAccounts(request.profileId).first()
        val error = when {
            name.isEmpty() -> "Hãy nhập tên sổ"
            existing.any { it.name.equals(name, ignoreCase = true) } -> "Đã có tài khoản tên \"$name\""
            request.amount !in 0..Money.MAX_AMOUNT -> "Số tiền không hợp lệ"
            request.fromWalletId != null && request.amount == 0L -> "Nhập số tiền gửi"
            request.fromWalletId != null && existing.none { it.id == request.fromWalletId && it.type != AccountType.DEBT_BOOK } -> "Hãy chọn ví nguồn"
            else -> null
        }
        if (error != null) return invalid(error)
        val maturity = request.termMonths?.let { Instant.ofEpochMilli(request.timestamp).atZone(zone).plusMonths(it.toLong()).toInstant().toEpochMilli() }
        val account = Account(
            profileId = request.profileId, name = name, type = AccountType.SAVING,
            initialBalance = if (request.fromWalletId == null) request.amount else 0,
            interestRateBps = request.interestRateBps, termMonths = request.termMonths, maturityAt = maturity,
            sortOrder = existing.size,
        )
        val id = when (val saved = accounts.save(account)) {
            is AppResult.Success -> saved.data
            is AppResult.Failure -> return saved
        }
        val from = request.fromWalletId ?: return AppResult.Success(id)
        return when (val moved = transfer(account.copy(id = id), from, request.amount, request.timestamp)) {
            is AppResult.Success -> AppResult.Success(id)
            is AppResult.Failure -> moved.also { accounts.delete(request.profileId, id, moveToId = null) }
        }
    }

    /** Gửi thêm vào sổ đang có. */
    suspend fun deposit(saving: Account, fromWalletId: Long, amount: Long, timestamp: Long): AppResult<Unit> {
        if (saving.type != AccountType.SAVING) return invalid("Chỉ gửi vào sổ tiết kiệm")
        return when (val r = transfer(saving, fromWalletId, amount, timestamp)) {
            is AppResult.Success -> AppResult.Success(Unit)
            is AppResult.Failure -> r
        }
    }

    private suspend fun transfer(saving: Account, from: Long, amount: Long, timestamp: Long): AppResult<Long> = save(
        TransactionDraft(
            profileId = saving.profileId, type = EntryType.TRANSFER, amount = amount, walletId = from,
            toWalletId = saving.id, timestamp = timestamp, note = "$NOTE_PREFIX${saving.name}",
        ),
    )

    private fun invalid(message: String) = AppResult.Failure(AppError.Validation(message))

    companion object {
        const val NOTE_PREFIX = "Gửi tiết kiệm: "
    }
}
