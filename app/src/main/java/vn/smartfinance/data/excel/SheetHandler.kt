package vn.smartfinance.data.excel

import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler
import vn.smartfinance.data.excel.XlsxReader.valueOf

/** SAX handler cho `xl/worksheets/sheetN.xml`: gom ô theo dòng, đặt đúng cột theo tham chiếu `r="B2"`. */
internal class SheetHandler(private val sharedStrings: List<String>) : DefaultHandler() {
    val rows = ArrayList<SheetRow>()

    private var rowNumber = 0
    private var cells = ArrayList<String?>()
    private var column = 0
    private var cellType: String? = null
    private var collecting = false
    private val text = StringBuilder()

    override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes) {
        when (XlsxReader.name(localName, qName)) {
            "row" -> {
                rowNumber = attributes.valueOf("r")?.toIntOrNull() ?: (rowNumber + 1)
                cells = ArrayList()
            }
            "c" -> {
                column = attributes.valueOf("r")?.let(::columnIndex) ?: cells.size
                cellType = attributes.valueOf("t")
                text.setLength(0)
            }
            "v", "t" -> collecting = true
        }
    }

    override fun endElement(uri: String?, localName: String?, qName: String?) {
        when (XlsxReader.name(localName, qName)) {
            "v", "t" -> collecting = false
            "c" -> putCell(resolveValue(text.toString()))
            "row" -> rows.add(SheetRow(rowNumber, cells))
        }
    }

    override fun characters(ch: CharArray, start: Int, length: Int) {
        if (collecting) text.appendRange(ch, start, start + length)
    }

    private fun resolveValue(raw: String): String? {
        if (raw.isEmpty()) return null
        return when (cellType) {
            "s" -> raw.trim().toIntOrNull()?.let { sharedStrings.getOrNull(it) }
            "b" -> if (raw.trim() == "1") "1" else "0"
            "e" -> null
            else -> raw
        }?.takeIf { it.isNotEmpty() }
    }

    private fun putCell(value: String?) {
        while (cells.size <= column) cells.add(null)
        cells[column] = value
    }

    companion object {
        /** "B12" → 1; "AA3" → 26. */
        fun columnIndex(reference: String): Int? {
            val letters = reference.takeWhile { it.isLetter() }.uppercase()
            if (letters.isEmpty()) return null
            return letters.fold(0) { acc, c -> acc * 26 + (c - 'A' + 1) } - 1
        }

        /** 0 → "A"; 26 → "AA". */
        fun columnName(index: Int): String {
            var n = index + 1
            val sb = StringBuilder()
            while (n > 0) {
                val rem = (n - 1) % 26
                sb.append('A' + rem)
                n = (n - 1) / 26
            }
            return sb.reverse().toString()
        }
    }
}
