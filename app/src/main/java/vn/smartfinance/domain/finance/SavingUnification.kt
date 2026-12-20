package vn.smartfinance.domain.finance

import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.domain.model.Investment
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Tiết kiệm chỉ còn MỘT nơi lưu: tài khoản SAVING (màn Tiết Kiệm). Khoản "Tiết kiệm" cũ của tab Đầu tư được đổi
 * thành sổ với số dư = gốc + lãi tới ngày đổi (D68).
 */
object SavingUnification {

    fun toAccount(saving: Investment, existingNames: List<String>, today: LocalDate, zone: ZoneId, sortOrder: Int): Account {
        val start = Instant.ofEpochMilli(saving.startAt).atZone(zone)
        return Account(
            profileId = saving.profileId,
            name = uniqueName(saving.name.trim().ifEmpty { DEFAULT_NAME }, existingNames),
            type = AccountType.SAVING,
            initialBalance = PortfolioCalculator.savingValue(saving, today, zone),
            interestRateBps = saving.interestRateBps.takeIf { it > 0 },
            termMonths = saving.termMonths.takeIf { it > 0 },
            maturityAt = saving.termMonths.takeIf { it > 0 }?.let { start.plusMonths(it.toLong()).toInstant().toEpochMilli() },
            sortOrder = sortOrder,
        )
    }

    /** Tên tài khoản là duy nhất trong hồ sơ: trùng ⇒ thêm " (2)", " (3)"… */
    fun uniqueName(name: String, existing: Collection<String>): String {
        if (name !in existing) return name
        return generateSequence(2) { it + 1 }.map { "$name ($it)" }.first { it !in existing }
    }

    private const val DEFAULT_NAME = "Sổ tiết kiệm"
}
