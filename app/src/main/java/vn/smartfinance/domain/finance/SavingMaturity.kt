package vn.smartfinance.domain.finance

import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.model.AccountType
import java.math.BigDecimal
import java.math.BigInteger
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Lãi ước tính của một sổ: [accrued] tạm tính tới hôm nay, [atMaturity] cả kỳ (tới ngày đáo hạn). */
data class InterestPreview(val accrued: Long, val atMaturity: Long)

/** Đáo hạn sổ tiết kiệm: nhận biết sổ tới hạn, ước tính lãi kỳ vừa qua, tính ngày đáo hạn kỳ mới. Kotlin thuần. */
object SavingMaturity {
    private const val DAYS_PER_YEAR = 365L
    private const val BPS = 10_000L

    /** Lãi suất không kỳ hạn khi rút trước hạn: 1%/năm. */
    const val EARLY_RATE_BPS = 100

    /** Sổ còn dùng, có ngày đáo hạn và đã tới hạn tại [now]. */
    fun isMatured(account: Account, now: Long): Boolean =
        account.type == AccountType.SAVING && !account.archived && account.maturityAt?.let { it <= now } == true

    fun matured(accounts: List<Account>, now: Long): List<Account> = accounts.filter { isMatured(it, now) }.sortedBy { it.maturityAt }

    /** Sổ đáo hạn trong [windowMillis] vừa qua — worker hằng ngày dùng để chỉ báo một lần cho mỗi lần đáo hạn. */
    fun maturedWithin(accounts: List<Account>, now: Long, windowMillis: Long): List<Account> =
        matured(accounts, now).filter { (it.maturityAt ?: 0) > now - windowMillis }

    /**
     * Lãi đơn ước tính của kỳ gửi hiện tại trên [balance]: từ đầu kỳ (đáo hạn − kỳ hạn) tới đáo hạn,
     * hoặc tới [until] nếu tất toán trước hạn. Thiếu lãi suất/kỳ hạn/ngày đáo hạn ⇒ 0.
     */
    fun estimatedInterest(account: Account, balance: Long, until: Long, zone: ZoneId): Long {
        val maturity = account.maturityAt ?: return 0
        val rate = account.interestRateBps?.takeIf { it > 0 } ?: return 0
        val start = termStart(account, zone) ?: return 0
        return simpleInterest(balance, rate, start, Instant.ofEpochMilli(minOf(until, maturity)).atZone(zone).toLocalDate())
    }

    /**
     * Lãi nhận khi rút [amount] vào ngày [at]: trước ngày đáo hạn ⇒ lãi không kỳ hạn [EARLY_RATE_BPS] tính từ đầu kỳ tới ngày rút;
     * từ ngày đáo hạn ⇒ lãi suất của sổ cho cả kỳ. Sổ không kỳ hạn hoặc thiếu lãi suất ⇒ 0 (người dùng tự nhập).
     */
    fun withdrawalInterest(account: Account, amount: Long, at: Long, zone: ZoneId): Long {
        val maturity = account.maturityAt ?: return 0
        val start = termStart(account, zone) ?: return 0
        if (isEarly(account, at)) return simpleInterest(amount, EARLY_RATE_BPS, start, Instant.ofEpochMilli(at).atZone(zone).toLocalDate())
        val rate = account.interestRateBps?.takeIf { it > 0 } ?: return 0
        return simpleInterest(amount, rate, start, Instant.ofEpochMilli(maturity).atZone(zone).toLocalDate())
    }

    /** Rút vào [at] là rút trước hạn (sổ có ngày đáo hạn và chưa tới). */
    fun isEarly(account: Account, at: Long): Boolean = account.maturityAt?.let { at < it } == true

    /** Số ngày đã gửi trong kỳ tính tới [at]. */
    fun daysHeld(account: Account, at: Long, zone: ZoneId): Long {
        val start = termStart(account, zone) ?: return 0
        return ChronoUnit.DAYS.between(start, Instant.ofEpochMilli(at).atZone(zone).toLocalDate()).coerceAtLeast(0)
    }

    private fun termStart(account: Account, zone: ZoneId): LocalDate? {
        val maturity = account.maturityAt ?: return null
        val months = account.termMonths?.takeIf { it > 0 } ?: return null
        return Instant.ofEpochMilli(maturity).atZone(zone).toLocalDate().minusMonths(months.toLong())
    }

    private fun simpleInterest(amount: Long, rateBps: Int, start: LocalDate, end: LocalDate): Long {
        if (amount <= 0) return 0
        val days = ChronoUnit.DAYS.between(start, end).coerceAtLeast(0)
        return (BigInteger.valueOf(amount) * BigInteger.valueOf(rateBps.toLong()) * BigInteger.valueOf(days) /
            BigInteger.valueOf(DAYS_PER_YEAR * BPS)).toLong()
    }

    /** Lãi tạm tính tới [now] và lãi cả kỳ; null khi sổ thiếu lãi suất/kỳ hạn/ngày đáo hạn. */
    fun interestPreview(account: Account, balance: Long, now: Long, zone: ZoneId): InterestPreview? {
        val maturity = account.maturityAt ?: return null
        if ((account.interestRateBps ?: 0) <= 0 || (account.termMonths ?: 0) <= 0) return null
        return InterestPreview(
            accrued = estimatedInterest(account, balance, now, zone),
            atMaturity = estimatedInterest(account, balance, maturity, zone),
        )
    }

    /** Lãi tạm tính tới [now] dạng lãi/lỗ (vốn = số dư sổ) để tab Đầu tư hiện như tài sản khác; null khi sổ thiếu thông tin lãi. */
    fun accruedProfit(account: Account, balance: Long, now: Long, zone: ZoneId): ProfitSummary? =
        interestPreview(account, balance, now, zone)?.let { ProfitSummary(it.accrued, balance) }

    /** 650 bps ⇒ "6,5"; 625 ⇒ "6,25". */
    fun formatRate(bps: Int): String =
        BigDecimal.valueOf(bps.toLong(), 2).stripTrailingZeros().toPlainString().replace('.', ',')

    /** Ngày đáo hạn của kỳ mới bắt đầu tại [from]. */
    fun nextMaturity(from: Long, termMonths: Int, zone: ZoneId): Long =
        Instant.ofEpochMilli(from).atZone(zone).plusMonths(termMonths.toLong()).toInstant().toEpochMilli()
}
