package vn.smartfinance.domain.usecase

import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.finance.SavingMaturity
import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.domain.repository.AccountRepository
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

/** Lãi suất/kỳ hạn/ngày gửi mới của kỳ hiện tại; null = bỏ trống. */
data class SavingTerms(val interestRateBps: Int?, val termMonths: Int?, val startAt: Long)

/**
 * Sửa lãi suất, kỳ hạn và ngày gửi của kỳ hiện tại; ngày đáo hạn tính lại = ngày gửi + kỳ hạn (không kỳ hạn ⇒ không đáo hạn).
 * Chỉ đổi thông tin sổ, không tạo giao dịch nên số dư không đổi.
 */
class UpdateSavingTermsUseCase @Inject constructor(private val accounts: AccountRepository) {
    suspend operator fun invoke(account: Account, terms: SavingTerms, now: Long, zone: ZoneId): AppResult<Unit> {
        val error = when {
            account.type != AccountType.SAVING -> "Chỉ sửa được sổ tiết kiệm"
            terms.interestRateBps != null && terms.interestRateBps !in 0..MAX_RATE_BPS -> "Lãi suất không hợp lệ"
            terms.termMonths != null && terms.termMonths !in 1..MAX_TERM_MONTHS -> "Kỳ hạn từ 1 đến $MAX_TERM_MONTHS tháng"
            terms.startAt > now -> "Ngày gửi không được ở tương lai"
            else -> null
        }
        if (error != null) return AppResult.Failure(AppError.Validation(error))
        val updated = account.copy(
            interestRateBps = terms.interestRateBps,
            termMonths = terms.termMonths,
            maturityAt = terms.termMonths?.let { SavingMaturity.nextMaturity(terms.startAt, it, zone) },
        )
        return when (val r = accounts.save(updated)) {
            is AppResult.Success -> AppResult.Success(Unit)
            is AppResult.Failure -> r
        }
    }

    companion object {
        const val MAX_RATE_BPS = 10_000
        const val MAX_TERM_MONTHS = 600

        /** Ngày gửi của kỳ hiện tại = đáo hạn − kỳ hạn; sổ chưa có kỳ hạn ⇒ [fallback]. */
        fun currentStart(account: Account, zone: ZoneId, fallback: Long): Long {
            val maturity = account.maturityAt ?: return fallback
            val months = account.termMonths?.takeIf { it > 0 } ?: return fallback
            return Instant.ofEpochMilli(maturity).atZone(zone).minusMonths(months.toLong()).toInstant().toEpochMilli()
        }
    }
}
