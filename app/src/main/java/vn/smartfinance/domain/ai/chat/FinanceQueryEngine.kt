package vn.smartfinance.domain.ai.chat

import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.finance.DebtBookBuilder
import vn.smartfinance.domain.finance.PersonDebt
import vn.smartfinance.domain.finance.TransactionFilters
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.Transaction
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

/** Dữ liệu một hồ sơ cho Hỏi đáp; [netWorth] = Tổng Tài Sản Ròng Toàn Diện. */
data class ChatData(
    val transactions: List<Transaction>,
    val categories: List<Category>,
    val debts: List<PersonDebt>,
    val netWorth: Long,
    val invested: Long,
) {
    internal val kinds: Map<Long, CategoryKind> = categories.associate { it.id to it.kind }
}

/**
 * Thực thi [ChatQuery] trên dữ liệu thật — mọi con số đến từ đây, AI chỉ diễn giải lại.
 * Chi/thu theo cùng quy ước Báo Cáo: danh mục EXPENSE/INCOME, bỏ giao dịch "Không Đưa Vào Báo Cáo".
 */
object FinanceQueryEngine {

    fun run(query: ChatQuery, data: ChatData, today: LocalDate, zone: ZoneId): ChatFacts = when (query.metric) {
        ChatMetric.SPENDING -> flow(query, data, today, zone, CategoryKind.EXPENSE)
        ChatMetric.INCOME -> flow(query, data, today, zone, CategoryKind.INCOME)
        ChatMetric.SAVING_RATE -> savingRate(query, data, today, zone)
        ChatMetric.TOP_SPENDING -> topSpending(query, data, today, zone)
        ChatMetric.DEBT -> debt(query, data, zone)
        ChatMetric.NET_WORTH -> netWorth(data)
        ChatMetric.UNKNOWN -> ChatFacts(HELP, emptyList(), found = false)
    }

    private fun flow(query: ChatQuery, data: ChatData, today: LocalDate, zone: ZoneId, kind: CategoryKind): ChatFacts {
        val period = query.period.label(today)
        val category = query.categoryName?.let { name -> data.categories.firstOrNull { same(it.name, name) } }
        val ids = category?.let { c -> setOf(c.id) + data.categories.filter { it.parentId == c.id }.map { it.id } }
        val txs = inPeriod(query, data, today, zone).filter { amountOf(it, data, kind) > 0 && (ids == null || it.categoryId in ids) }
        val total = txs.sumOf { amountOf(it, data, kind) }
        val verb = if (kind == CategoryKind.EXPENSE) "chi" else "thu"
        val target = category?.let { " cho ${it.name}" } ?: ""
        val lines = listOf("Kỳ: $period", "Tổng $verb$target: ${Money.format(total)}", "Số giao dịch: ${txs.size}") +
            topCategories(txs, data, kind).map { "Trong đó ${it.first}: ${Money.format(it.second)}" }
        val answer = "${period.replaceFirstChar(Char::uppercase)} bạn đã $verb ${Money.format(total)}$target (${txs.size} giao dịch)."
        return ChatFacts(answer, lines)
    }

    private fun savingRate(query: ChatQuery, data: ChatData, today: LocalDate, zone: ZoneId): ChatFacts {
        val txs = inPeriod(query, data, today, zone)
        val income = txs.sumOf { amountOf(it, data, CategoryKind.INCOME) }
        val expense = txs.sumOf { amountOf(it, data, CategoryKind.EXPENSE) }
        val period = query.period.label(today)
        val rate = if (income > 0) (income - expense) * 100.0 / income else null
        val rateText = rate?.let(Money::percent) ?: "chưa tính được (không có thu nhập)"
        val lines = listOf("Kỳ: $period", "Tổng thu: ${Money.format(income)}", "Tổng chi: ${Money.format(expense)}",
            "Còn lại: ${Money.format(income - expense, signed = true)}", "Tỷ lệ tiết kiệm ròng: $rateText")
        return ChatFacts("Tỷ lệ tiết kiệm ròng $period: $rateText (thu ${Money.format(income)}, chi ${Money.format(expense)}).", lines)
    }

    private fun topSpending(query: ChatQuery, data: ChatData, today: LocalDate, zone: ZoneId): ChatFacts {
        val txs = inPeriod(query, data, today, zone)
        val top = topCategories(txs, data, CategoryKind.EXPENSE, TOP_COUNT)
        val period = query.period.label(today)
        if (top.isEmpty()) return ChatFacts("Không có khoản chi nào $period.", listOf("Kỳ: $period", "Không có khoản chi"))
        val lines = listOf("Kỳ: $period") + top.mapIndexed { i, (name, value) -> "${i + 1}. $name: ${Money.format(value)}" }
        return ChatFacts("Nhóm chi nhiều nhất $period: ${top.first().first} (${Money.format(top.first().second)}).", lines)
    }

    private fun debt(query: ChatQuery, data: ChatData, zone: ZoneId): ChatFacts {
        val name = query.personName
        if (name == null) {
            val summary = DebtBookBuilder.summarize(data.debts)
            val open = data.debts.filter { it.outstanding != 0L }.take(TOP_COUNT)
            val lines = listOf("Người khác đang nợ bạn: ${Money.format(summary.receivable)}", "Bạn đang nợ: ${Money.format(summary.payable)}") +
                open.map { "${it.displayName}: ${position(it.outstanding)}" }
            return ChatFacts("Người khác đang nợ bạn ${Money.format(summary.receivable)}; bạn đang nợ ${Money.format(summary.payable)}.", lines)
        }
        val key = personKey(name)
        val person = data.debts.firstOrNull { personKey(it.displayName) == key }
            ?: return ChatFacts("Không tìm thấy khoản nợ nào với $name trong Sổ Nợ.", listOf("Không có khoản nợ với $name"), found = false)
        val open = person.loans.count { it.outstanding != 0L }
        val lines = listOf("Người: ${person.displayName}", "Còn lại: ${position(person.outstanding)}",
            "Số khoản chưa xong: $open / ${person.loans.size}", "Giao dịch gần nhất: ${dateOf(person.lastActivityAt, zone)}")
        val answer = when {
            person.outstanding > 0 -> "${person.displayName} đang nợ bạn tổng cộng ${Money.format(person.outstanding)} ($open khoản chưa trả xong)."
            person.outstanding < 0 -> "Bạn đang nợ ${person.displayName} tổng cộng ${Money.format(-person.outstanding)}."
            else -> "${person.displayName} và bạn đã thanh toán xong, không còn nợ."
        }
        return ChatFacts(answer, lines)
    }

    private fun netWorth(data: ChatData): ChatFacts {
        val lines = listOf("Tổng tài sản ròng toàn diện: ${Money.format(data.netWorth)}", "Trong đó đầu tư: ${Money.format(data.invested)}")
        return ChatFacts("Tổng tài sản ròng toàn diện của bạn hiện là ${Money.format(data.netWorth)}.", lines)
    }

    private fun inPeriod(query: ChatQuery, data: ChatData, today: LocalDate, zone: ZoneId): List<Transaction> {
        val (start, end) = query.period.range(today)
        val from = start.atStartOfDay(zone).toInstant().toEpochMilli()
        val to = end.atStartOfDay(zone).toInstant().toEpochMilli()
        return data.transactions.filter { it.timestamp in from until to }
    }

    /** Số tiền dương nếu giao dịch thuộc loại [kind] và được tính vào báo cáo, ngược lại 0. */
    private fun amountOf(tx: Transaction, data: ChatData, kind: CategoryKind): Long {
        if (tx.excludeFromReport) return 0
        val k = data.kinds[tx.categoryId] ?: return 0
        return if (k == kind) abs(tx.amount) else 0
    }

    /** Gom theo nhóm cha, lớn trước. */
    private fun topCategories(txs: List<Transaction>, data: ChatData, kind: CategoryKind, limit: Int = 3): List<Pair<String, Long>> {
        val byId = data.categories.associateBy { it.id }
        return txs.groupBy { tx -> byId[tx.categoryId]?.let { it.parentId ?: it.id } }
            .mapNotNull { (id, list) -> byId[id]?.name?.let { it to list.sumOf { tx -> amountOf(tx, data, kind) } } }
            .filter { it.second > 0 }.sortedByDescending { it.second }.take(limit)
    }

    private fun position(outstanding: Long) =
        if (outstanding >= 0) "nợ bạn ${Money.format(outstanding)}" else "bạn nợ ${Money.format(-outstanding)}"

    private fun dateOf(millis: Long, zone: ZoneId) = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate().let {
        "%02d/%02d/%d".format(it.dayOfMonth, it.monthValue, it.year)
    }

    private fun same(a: String, b: String) = TransactionFilters.normalize(a) == TransactionFilters.normalize(b)

    private fun personKey(name: String) =
        TransactionFilters.normalize(name).split(Regex("\\s+")).filter { it.isNotEmpty() && it !in HONORIFICS }.joinToString(" ")

    private const val TOP_COUNT = 5
    private val HONORIFICS = setOf("anh", "chi", "em", "co", "chu", "bac", "ong", "ba", "di", "cau", "mo", "thim", "ban")

    val HELP = "Mình trả lời được các câu hỏi về dữ liệu của bạn, ví dụ:\n" +
        "• Tháng này tôi tiêu hết bao nhiêu cho công việc?\n" +
        "• Anh Toàn đang mượn tổng cộng bao nhiêu tiền?\n" +
        "• Tỷ lệ tiết kiệm 6 tháng qua của tôi là bao nhiêu?\n" +
        "• Năm nay tôi chi nhiều nhất vào đâu?\n" +
        "• Tổng tài sản ròng của tôi là bao nhiêu?"
}
