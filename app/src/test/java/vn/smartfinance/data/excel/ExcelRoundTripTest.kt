package vn.smartfinance.data.excel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipInputStream

/** Export ra phải import lại được 100% (CLAUDE.md §3). */
class ExcelRoundTripTest {

    private val original = RecordRowMapper.map(XlsxReader.readFirstSheet(File(RecordRowMapperTest.SAMPLE).inputStream()))
        .records.map { it.second }

    private fun export(rows: List<RecordRow>): ByteArray = ByteArrayOutputStream().also { out ->
        XlsxWriter.write(out, RecordColumns.SHEET_NAME, RecordColumns.ORDER, rows.asSequence().map(ExcelExporter::toCells))
    }.toByteArray()

    @Test
    fun `xuat roi nhap lai giu nguyen toan bo 996 giao dich`() {
        val reimported = RecordRowMapper.map(XlsxReader.readFirstSheet(ByteArrayInputStream(export(original))))
        assertEquals(0, reimported.repairedRows)
        assertTrue(reimported.issues.isEmpty())
        assertEquals(original, reimported.records.map { it.second })
    }

    @Test
    fun `header dung 11 cot theo thu tu chuan`() {
        val header = XlsxReader.readFirstSheet(ByteArrayInputStream(export(original))).first()
        assertEquals(1, header.number)
        assertEquals(RecordColumns.ORDER, header.cells)
    }

    @Test
    fun `so tien dung dinh dang #,##0`() {
        val parts = unzip(export(original.take(3)))
        assertTrue(parts.getValue("xl/styles.xml").contains("""<xf numFmtId="3""""))
        val sheet = parts.getValue("xl/worksheets/sheet1.xml")
        assertTrue(sheet.contains("""<c r="B2" s="2"><v>-639000</v></c>"""))
        assertTrue(sheet.contains("""<c r="A2" t="inlineStr"><is><t xml:space="preserve">2023-10-06 11:28:56</t></is></c>"""))
    }

    @Test
    fun `ky tu dac biet trong ghi chu duoc escape va doc lai dung`() {
        val tricky = original.first().copy(note = "A & B <c> \"d\" 'e', f\u0001")
        val back = RecordRowMapper.map(XlsxReader.readFirstSheet(ByteArrayInputStream(export(listOf(tricky)))))
        assertEquals("A & B <c> \"d\" 'e', f", back.records.single().second.note)
    }

    private fun unzip(bytes: ByteArray): Map<String, String> = ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
        generateSequence { zip.nextEntry }.associate { it.name to zip.readBytes().toString(Charsets.UTF_8) }
    }
}
