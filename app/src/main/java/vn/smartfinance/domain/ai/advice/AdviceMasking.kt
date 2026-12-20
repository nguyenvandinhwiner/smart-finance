package vn.smartfinance.domain.ai.advice

import vn.smartfinance.core.security.MaskedText
import vn.smartfinance.core.security.PiiMasker

/**
 * Che PII cho Gợi ý danh mục & ngân sách: mọi chuỗi (tên danh mục, tên cha, ghi chú) gộp thành một văn bản,
 * che một lần bằng [PiiMasker] (token thống nhất), rồi tách lại theo dòng. Lệch số dòng ⇒ bỏ hết ghi chú
 * (an toàn hơn gửi sai), tên danh mục giữ bản đã che.
 */
object AdviceMasking {
    private val LINE_BREAKS = Regex("[\\r\\n]+")

    fun mask(input: AdviceInput, people: List<String>): Pair<AdviceInput, MaskedText> {
        val strings = input.categories.flatMap { c -> listOf(c.name, c.parent.orEmpty()) + c.notes.map { it.text } }
            .map { it.replace(LINE_BREAKS, " ") }
        val masked = PiiMasker.mask(strings.joinToString("\n"), people)
        val lines = masked.text.split("\n")
        if (lines.size != strings.size) {
            val names = PiiMasker.mask(input.categories.joinToString("\n") { "${it.name}\n${it.parent.orEmpty()}" }, people)
            val nameLines = names.text.split("\n")
            val safe = input.categories.mapIndexed { i, c ->
                c.copy(name = nameLines.getOrElse(i * 2) { "?" }, parent = c.parent?.let { nameLines.getOrElse(i * 2 + 1) { "?" } }, notes = emptyList())
            }
            return input.copy(categories = safe) to names
        }
        var index = 0
        val safe = input.categories.map { c ->
            val name = lines[index++]
            val parent = lines[index++].takeIf { c.parent != null }
            val notes = c.notes.map { n -> n.copy(text = lines[index++]) }
            c.copy(name = name, parent = parent, notes = notes)
        }
        return input.copy(categories = safe) to masked
    }

    fun restore(plan: AdvicePlan, masked: MaskedText): AdvicePlan {
        fun r(text: String) = masked.restore(text) ?: text
        return AdvicePlan(
            summary = r(plan.summary),
            categories = plan.categories.map { it.copy(parent = r(it.parent), name = r(it.name), source = r(it.source), reason = r(it.reason)) },
            budgets = plan.budgets.map { it.copy(category = r(it.category), reason = r(it.reason)) },
        )
    }
}
