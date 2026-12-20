package vn.smartfinance.domain.finance

import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.Transaction
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.pow

/** Số liệu thực tế từ giao dịch: trung bình các THÁNG ĐỦ gần nhất (không tính tháng đang dở). */
data class FireBaseline(
    val months: Int,
    val avgMonthlyExpense: Long,
    val avgMonthlyIncome: Long,
) {
    /** Tỷ lệ tiết kiệm ròng (%) = (thu − chi) / thu; null khi không có thu nhập. */
    val savingRatePercent: Double?
        get() = if (avgMonthlyIncome > 0) (avgMonthlyIncome - avgMonthlyExpense) * 100.0 / avgMonthlyIncome else null

    val monthlySaving: Long get() = (avgMonthlyIncome - avgMonthlyExpense).coerceAtLeast(0)
}

/** Một mức rút vốn an toàn: FI Number = chi tiêu năm / tỷ lệ rút; [monthsToReach] null = quá [FireCalculator.MAX_YEARS] năm. */
data class FireTarget(val withdrawalRateBps: Int, val fiNumber: Long, val monthsToReach: Int?)

/**
 * Kịch bản tích luỹ so với giả định "Kỳ vọng": lợi suất ±[returnDeltaBps], vốn góp × [num]/[den]
 * (mẫu: 7%/25tr · 9,5%/30tr · 12%/35tr).
 */
enum class FireScenario(val label: String, val returnDeltaBps: Int, val num: Long, val den: Long) {
    CONSERVATIVE("Thận trọng", -250, 5, 6),
    EXPECTED("Kỳ vọng", 0, 1, 1),
    OPTIMISTIC("Tối ưu", 250, 7, 6),
    ;

    fun returnBps(base: Int): Int = (base + returnDeltaBps).coerceAtLeast(0)
    fun contribution(base: Long): Long = base * num / den
}

data class FirePlan(
    val targets: List<FireTarget>,
    /** Vốn dự phóng cuối mỗi năm, phần tử 0 = hiện tại. */
    val yearlyCapital: List<Long>,
)

/**
 * FIRE (Financial Independence, Retire Early). Dự phóng là ước lượng, không phải tiền thật nên dùng Double
 * cho lãi kép rồi làm tròn về Long; số liệu đầu vào và FI Number vẫn là Long (CLAUDE.md §3).
 */
object FireCalculator {
    val WITHDRAWAL_RATES_BPS = listOf(350, 400, 500)
    const val MAX_YEARS = 60
    private const val MONTHS_PER_YEAR = 12
    private const val BPS = 10_000.0

    fun baseline(
        transactions: List<Transaction>,
        categories: List<Category>,
        current: YearMonth,
        zone: ZoneId,
        maxMonths: Int = 12,
    ): FireBaseline {
        val flow = FlowClassifier(categories)
        val first = transactions.minByOrNull { it.timestamp }?.let { YearMonth.from(it.date(zone)) }
            ?: return FireBaseline(0, 0, 0)
        val from = maxOf(first, current.minusMonths(maxMonths.toLong()))
        val months = from.until(current, ChronoUnit.MONTHS).toInt()
        // Chưa có tháng đủ nào (mới dùng app) ⇒ tạm dùng tháng hiện tại.
        val (start, count) = if (months > 0) from to months else current to 1
        val end = start.plusMonths(count.toLong())
        val inWindow = transactions.filter { YearMonth.from(it.date(zone)).let { m -> m >= start && m < end } }
        return FireBaseline(count, inWindow.sumOf(flow::expense) / count, inWindow.sumOf(flow::income) / count)
    }

    /** Mức chuẩn (rút 4%/năm) và mức tối thiểu Lean FIRE (rút 5%/năm). */
    const val STANDARD_BPS = 400
    const val LEAN_BPS = 500

    /** Tiến độ tới [target] theo phần trăm, chặn trong 0..100. */
    fun progressPercent(capital: Long, target: Long): Double =
        if (target <= 0) 100.0 else (capital.coerceAtLeast(0) * 100.0 / target).coerceIn(0.0, 100.0)

    /** Thu nhập thụ động mỗi tháng nếu rút [rateBps]/năm từ [capital]. */
    fun monthlyPassiveIncome(capital: Long, rateBps: Int = STANDARD_BPS): Long =
        (capital.coerceAtLeast(0) * rateBps / BPS / MONTHS_PER_YEAR).toLong()

    fun fiNumber(annualExpense: Long, withdrawalRateBps: Int): Long = (annualExpense * BPS / withdrawalRateBps).toLong()

    fun plan(annualExpense: Long, startCapital: Long, monthlyContribution: Long, annualReturnBps: Int): FirePlan {
        val monthlyRate = (1 + annualReturnBps / BPS).pow(1.0 / MONTHS_PER_YEAR) - 1
        val targets = WITHDRAWAL_RATES_BPS.map { FireTarget(it, fiNumber(annualExpense, it), null) }.toMutableList()
        val yearly = mutableListOf(startCapital)
        var capital = startCapital.toDouble()
        for (month in 0..MAX_YEARS * MONTHS_PER_YEAR) {
            targets.replaceAll { t -> if (t.monthsToReach == null && capital >= t.fiNumber) t.copy(monthsToReach = month) else t }
            if (month > 0 && month % MONTHS_PER_YEAR == 0) yearly += capital.toLong()
            if (targets.all { it.monthsToReach != null } && month % MONTHS_PER_YEAR == 0 && yearly.size > reachYears(targets)) break
            capital = capital * (1 + monthlyRate) + monthlyContribution
        }
        return FirePlan(targets, yearly)
    }

    /** Vẽ thêm 2 năm sau mốc xa nhất để thấy đường vượt mục tiêu. */
    private fun reachYears(targets: List<FireTarget>): Int =
        (targets.maxOf { it.monthsToReach ?: 0 } + MONTHS_PER_YEAR - 1) / MONTHS_PER_YEAR + 2
}
