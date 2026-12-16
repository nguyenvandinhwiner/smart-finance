package vn.smartfinance.domain.ai.chat

import vn.smartfinance.domain.finance.TransactionFilters

/**
 * Hiểu câu hỏi tiếng Việt bằng từ khoá (bộ xử lý Offline, đồng thời là phương án dự phòng khi cloud lỗi).
 * So khớp trên văn bản bỏ dấu; tên người phải đứng sau từ xưng hô (anh, chị…) hoặc viết hoa để không nhầm
 * "toàn bộ" với tên "Toàn".
 */
object ChatQuestionParser {

    fun parse(question: String, categoryNames: List<String>, people: List<String>): ChatQuery {
        val tokens = question.split(SPACES).filter(String::isNotEmpty)
        val words = tokens.map { TransactionFilters.normalize(it).filter { c -> c.isLetterOrDigit() || c == '%' } }
        val text = " " + words.joinToString(" ") + " "
        val person = findPerson(tokens, words, people)
        val category = findCategory(text, categoryNames)
        val metric = metric(text, person != null, category != null)
        return ChatQuery(metric, period(text, metric), category, person)
    }

    private fun metric(text: String, hasPerson: Boolean, hasCategory: Boolean): ChatMetric = when {
        hasPerson || DEBT.any(text::contains) -> ChatMetric.DEBT
        " ty le " in text || " tiet kiem " in text && !hasCategory -> ChatMetric.SAVING_RATE
        NET_WORTH.any(text::contains) -> ChatMetric.NET_WORTH
        TOP.any(text::contains) -> ChatMetric.TOP_SPENDING
        INCOME.any(text::contains) -> ChatMetric.INCOME
        SPENDING.any(text::contains) || hasCategory -> ChatMetric.SPENDING
        else -> ChatMetric.UNKNOWN
    }

    private fun period(text: String, metric: ChatMetric): ChatPeriod {
        MONTHS.find(text)?.let { m ->
            val n = m.groupValues[1].toIntOrNull() ?: NUMBER_WORDS[m.groupValues[1]] ?: return@let
            return ChatPeriod(ChatPeriodKind.LAST_N_MONTHS, n.coerceIn(1, ChatPeriod.MAX_MONTHS))
        }
        return when {
            " hom nay " in text -> ChatPeriod(ChatPeriodKind.TODAY)
            LAST_MONTH.any(text::contains) -> ChatPeriod(ChatPeriodKind.LAST_MONTH)
            " thang nay " in text -> ChatPeriod(ChatPeriodKind.THIS_MONTH)
            LAST_YEAR.any(text::contains) -> ChatPeriod(ChatPeriodKind.LAST_YEAR)
            " nam nay " in text -> ChatPeriod(ChatPeriodKind.THIS_YEAR)
            ALL_TIME.any(text::contains) -> ChatPeriod(ChatPeriodKind.ALL_TIME)
            metric == ChatMetric.DEBT || metric == ChatMetric.NET_WORTH -> ChatPeriod(ChatPeriodKind.ALL_TIME)
            else -> ChatPeriod(ChatPeriodKind.THIS_MONTH)
        }
    }

    /** Danh mục được nhắc tới: khớp tên đầy đủ hoặc một vế ("Công Việc & Học Tập" ⇒ "công việc"); vế dài nhất thắng. */
    private fun findCategory(text: String, names: List<String>): String? = names
        .flatMap { name -> (listOf(name) + name.split('&', ',', '/')).map { TransactionFilters.normalize(it) to name } }
        .filter { (part, _) -> part.length >= MIN_PART && " $part " in text }
        .maxByOrNull { it.first.length }?.second

    private fun findPerson(tokens: List<String>, words: List<String>, people: List<String>): String? {
        val candidates = people.mapNotNull { name ->
            val parts = TransactionFilters.normalize(name).split(SPACES).filter { it !in HONORIFICS && it.isNotEmpty() }
            parts.takeIf { it.isNotEmpty() }?.let { name to it }
        }.sortedByDescending { it.second.size }
        for ((name, parts) in candidates) {
            for (i in 0..words.size - parts.size) {
                if (words.subList(i, i + parts.size) != parts) continue
                val polite = i > 0 && words[i - 1] in HONORIFICS
                if (polite || tokens[i].firstOrNull()?.isUpperCase() == true && i > 0) return name
            }
        }
        return null
    }

    private const val MIN_PART = 2
    private val SPACES = Regex("\\s+")
    private val MONTHS = Regex(""" (\d{1,2}|muoi hai|mot|hai|ba|bon|nam|sau|bay|tam|chin|muoi) thang(?: (?:qua|gan day|gan nhat|vua qua|truoc|nay))? """)
    private val NUMBER_WORDS = mapOf(
        "mot" to 1, "hai" to 2, "ba" to 3, "bon" to 4, "nam" to 5, "sau" to 6, "bay" to 7, "tam" to 8, "chin" to 9,
        "muoi" to 10, "muoi hai" to 12,
    )
    private val HONORIFICS = setOf("anh", "chi", "em", "co", "chu", "bac", "ong", "ba", "di", "cau", "mo", "thim", "ban")
    private val DEBT = listOf(" muon ", " no ", " vay ", " chua tra ", " thieu ", " cho vay ")
    private val NET_WORTH = listOf(" tai san ", " rong ", " tong tien ", " co bao nhieu tien ", " con bao nhieu tien ")
    private val TOP = listOf(" nhieu nhat ", " top ", " chi vao dau ", " tieu vao dau ", " danh muc nao ", " khoan nao ")
    private val INCOME = listOf(" thu nhap ", " luong ", " kiem duoc ", " thu ve ", " thu duoc ", " tien vao ")
    private val SPENDING = listOf(" tieu ", " chi ", " ton ", " mua ", " het bao nhieu ", " xai ", " tien ra ")
    private val LAST_MONTH = listOf(" thang truoc ", " thang roi ")
    private val LAST_YEAR = listOf(" nam ngoai ", " nam truoc ", " nam roi ")
    private val ALL_TIME = listOf(" tu truoc den nay ", " tu truoc toi nay ", " tat ca ", " tu dau ", " tong cong ")
}
