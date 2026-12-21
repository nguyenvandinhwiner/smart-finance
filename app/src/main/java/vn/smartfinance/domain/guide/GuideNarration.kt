package vn.smartfinance.domain.guide

/** Một câu đọc; [part] cho biết đang đọc phần nào của mục để màn hình tô sáng. */
data class GuideUtterance(val id: String, val sectionId: String, val part: GuidePart, val text: String)

sealed interface GuidePart {
    data object Intro : GuidePart
    data class Step(val index: Int) : GuidePart
    data object Tip : GuidePart
}

/** Dựng lời thuyết minh tiếng Việt từ nội dung [UserGuide] (thuần Kotlin, có unit test). */
object GuideNarration {

    fun utterances(section: GuideSection): List<GuideUtterance> = buildList {
        add(GuideUtterance("${section.id}:intro", section.id, GuidePart.Intro, forSpeech("${section.title}. ${section.summary}")))
        section.steps.forEachIndexed { i, step ->
            add(GuideUtterance("${section.id}:step$i", section.id, GuidePart.Step(i), forSpeech("Bước ${i + 1}. $step")))
        }
        section.tip?.let { add(GuideUtterance("${section.id}:tip", section.id, GuidePart.Tip, forSpeech("Mẹo nhỏ. $it"))) }
    }

    fun all(sections: List<GuideSection> = UserGuide.sections): List<GuideUtterance> = sections.flatMap(::utterances)

    /** Đổi chữ viết tắt/kí hiệu sang cách đọc tự nhiên để giọng đọc không đánh vần. */
    fun forSpeech(text: String): String = REPLACEMENTS.fold(text) { acc, (pattern, spoken) -> pattern.replace(acc, spoken) }
        .replace(SPACES, " ")
        .trim()

    private val SPACES = Regex("\\s+")

    private val REPLACEMENTS: List<Pair<Regex, String>> = listOf(
        Regex("(\\d+(?:[.,]\\d+)?)\\s?tr\\b", RegexOption.IGNORE_CASE) to "$1 triệu",
        Regex("(\\d+(?:[.,]\\d+)?)\\s?k\\b", RegexOption.IGNORE_CASE) to "$1 nghìn",
        Regex("(\\d+(?:[.,]\\d+)?)\\s?%") to "$1 phần trăm",
        Regex("\\bAPI Key\\b") to "mã A P I",
        Regex("\\bAI\\b") to "Ây Ai",
        Regex("\\bOCR\\b") to "nhận dạng chữ",
        Regex("\\s*[›»→–—]\\s*") to ", ",
    )
}
