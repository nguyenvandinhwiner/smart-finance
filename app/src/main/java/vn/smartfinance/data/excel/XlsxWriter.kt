package vn.smartfinance.data.excel

import java.io.OutputStream
import java.io.Writer
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Ô khi ghi: chuỗi (inline string) hoặc số nguyên; [grouped] = định dạng `#,##0`. */
sealed interface XlsxCell {
    data class Text(val value: String) : XlsxCell
    data class Number(val value: Long, val grouped: Boolean = false) : XlsxCell
}

/** Một sheet cần ghi; sheet đầu tiên luôn là bảng giao dịch 11 cột (công cụ khác chỉ đọc sheet đầu). */
data class XlsxSheet(val name: String, val header: List<String>, val rows: Sequence<List<XlsxCell?>>)

/**
 * Bộ ghi `.xlsx` tối giản nhiều sheet, ghi luồng (không giữ cả bảng trong bộ nhớ XML).
 * Style: 0 = mặc định, 1 = header đậm, 2 = số `#,##0` (numFmtId 3 dựng sẵn của Excel).
 */
object XlsxWriter {
    private const val STYLE_HEADER = 1
    private const val STYLE_GROUPED = 2

    fun write(output: OutputStream, sheetName: String, header: List<String>, rows: Sequence<List<XlsxCell?>>) =
        write(output, listOf(XlsxSheet(sheetName, header, rows)))

    fun write(output: OutputStream, sheets: List<XlsxSheet>) {
        require(sheets.isNotEmpty()) { "Cần ít nhất một sheet" }
        val zip = ZipOutputStream(output)
        zip.putText("[Content_Types].xml", contentTypesXml(sheets.size))
        zip.putText("_rels/.rels", ROOT_RELS)
        zip.putText("xl/_rels/workbook.xml.rels", workbookRelsXml(sheets.size))
        zip.putText("xl/styles.xml", STYLES)
        zip.putText("xl/workbook.xml", workbookXml(sheets.map { it.name }))
        sheets.forEachIndexed { index, sheet ->
            zip.putNextEntry(ZipEntry("xl/worksheets/sheet${index + 1}.xml"))
            val writer = zip.bufferedWriter(Charsets.UTF_8)
            writeSheet(writer, sheet.header, sheet.rows)
            writer.flush()
            zip.closeEntry()
        }
        zip.finish()
        zip.flush()
    }

    private fun writeSheet(w: Writer, header: List<String>, rows: Sequence<List<XlsxCell?>>) {
        w.write(XML_DECL)
        w.write("""<worksheet xmlns="$NS_MAIN"><sheetViews><sheetView workbookViewId="0">""")
        w.write("""<pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews>""")
        w.write("<cols>")
        header.indices.forEach { w.write("""<col min="${it + 1}" max="${it + 1}" width="${columnWidth(header[it])}" customWidth="1"/>""") }
        w.write("</cols><sheetData>")
        writeRow(w, 1, header.map { XlsxCell.Text(it) }, headerRow = true)
        rows.forEachIndexed { index, cells -> writeRow(w, index + 2, cells, headerRow = false) }
        w.write("</sheetData></worksheet>")
    }

    private fun writeRow(w: Writer, rowNumber: Int, cells: List<XlsxCell?>, headerRow: Boolean) {
        w.write("""<row r="$rowNumber">""")
        cells.forEachIndexed { col, cell ->
            val ref = SheetHandler.columnName(col) + rowNumber
            when (cell) {
                is XlsxCell.Text -> {
                    val style = if (headerRow) """ s="$STYLE_HEADER"""" else ""
                    w.write("""<c r="$ref"$style t="inlineStr"><is><t xml:space="preserve">${escape(cell.value)}</t></is></c>""")
                }
                is XlsxCell.Number -> {
                    val style = if (cell.grouped) """ s="$STYLE_GROUPED"""" else ""
                    w.write("""<c r="$ref"$style><v>${cell.value}</v></c>""")
                }
                null -> Unit
            }
        }
        w.write("</row>")
    }

    private fun columnWidth(header: String) = when (header) {
        RecordColumns.NOTE -> 58
        RecordColumns.TIME, RecordColumns.EXCLUDE -> 22
        else -> 16
    }

    /** Escape XML và bỏ ký tự điều khiển không hợp lệ trong XML 1.0. */
    internal fun escape(value: String): String = buildString(value.length) {
        value.forEach { c ->
            when {
                c == '&' -> append("&amp;")
                c == '<' -> append("&lt;")
                c == '>' -> append("&gt;")
                c == '"' -> append("&quot;")
                c < ' ' && c != '\t' && c != '\n' && c != '\r' -> Unit
                else -> append(c)
            }
        }
    }

    private fun ZipOutputStream.putText(path: String, xml: String) {
        putNextEntry(ZipEntry(path))
        write(xml.toByteArray(Charsets.UTF_8))
        closeEntry()
    }

    private fun workbookXml(names: List<String>) = XML_DECL +
        """<workbook xmlns="$NS_MAIN" xmlns:r="$NS_REL"><sheets>""" +
        names.mapIndexed { i, name -> """<sheet name="${escape(name)}" sheetId="${i + 1}" r:id="rId${i + 1}"/>""" }.joinToString("") +
        "</sheets></workbook>"

    /** rId1..rIdN = các sheet, rId(N+1) = styles. */
    private fun workbookRelsXml(count: Int) = XML_DECL + """<Relationships xmlns="$NS_PKG">""" +
        (1..count).joinToString("") { """<Relationship Id="rId$it" Type="$NS_REL/worksheet" Target="worksheets/sheet$it.xml"/>""" } +
        """<Relationship Id="rId${count + 1}" Type="$NS_REL/styles" Target="styles.xml"/></Relationships>"""

    private fun contentTypesXml(count: Int) = XML_DECL +
        """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""" +
        """<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""" +
        """<Default Extension="xml" ContentType="application/xml"/>""" +
        """<Override PartName="/xl/workbook.xml" ContentType="$CT_BASE.sheet.main+xml"/>""" +
        (1..count).joinToString("") { """<Override PartName="/xl/worksheets/sheet$it.xml" ContentType="$CT_BASE.worksheet+xml"/>""" } +
        """<Override PartName="/xl/styles.xml" ContentType="$CT_BASE.styles+xml"/></Types>"""

    private const val XML_DECL = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>"""
    private const val NS_MAIN = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
    private const val NS_REL = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    private const val NS_PKG = "http://schemas.openxmlformats.org/package/2006/relationships"
    private const val CT_BASE = "application/vnd.openxmlformats-officedocument.spreadsheetml"

    private val ROOT_RELS = XML_DECL + """<Relationships xmlns="$NS_PKG">""" +
        """<Relationship Id="rId1" Type="$NS_REL/officeDocument" Target="xl/workbook.xml"/></Relationships>"""

    private val STYLES = XML_DECL + """<styleSheet xmlns="$NS_MAIN">""" +
        """<fonts count="2"><font><sz val="11"/><name val="Calibri"/></font>""" +
        """<font><b/><sz val="11"/><name val="Calibri"/></font></fonts>""" +
        """<fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills>""" +
        """<borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>""" +
        """<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>""" +
        """<cellXfs count="3"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>""" +
        """<xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/>""" +
        """<xf numFmtId="3" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/></cellXfs>""" +
        """<cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles></styleSheet>"""
}
