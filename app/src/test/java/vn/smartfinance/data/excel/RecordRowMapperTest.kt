package vn.smartfinance.data.excel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Đọc tệp mẫu thật `finance_assist_records.xlsx` ở thư mục gốc dự án. */
class RecordRowMapperTest {

    private val sheet = RecordRowMapper.map(XlsxReader.readFirstSheet(File(SAMPLE).inputStream()))

    @Test
    fun `doc du 996 dong cua tep mau, khong dong nao loi`() {
        assertEquals(996, sheet.records.size)
        assertTrue("Lỗi: ${sheet.issues}", sheet.issues.isEmpty())
    }

    @Test
    fun `tu sua dong lech cot do dau phay trong ghi chu`() {
        assertEquals(1, sheet.repairedRows)
        val row = sheet.records.first { it.first == 995 }.second
        assertEquals("Cho a Toàn mượn, mua túi zip (VO SON)", row.note)
        assertNull(row.transactionCode)
        assertEquals("2", row.transactionType)
        assertEquals("A Toàn", row.person)
    }

    @Test
    fun `anh xa dung gia tri dong dau tien`() {
        val (number, row) = sheet.records.first()
        assertEquals(2, number)
        assertEquals("2023-10-06 11:28:56", ExcelExporter.formatTime(row.timestamp))
        assertEquals(-639_000L, row.amount)
        assertEquals("VND", row.currency)
        assertEquals("Tiền Thẻ", row.wallet)
        assertEquals("Đồ Tiện Ích", row.category)
        assertEquals(false, row.excludeFromReport)
        assertEquals("Mua máy xay sữa hạt", row.note)
    }

    @Test
    fun `thong ke vi, danh muc va khoa no khop khao sat`() {
        val rows = sheet.records.map { it.second }
        assertEquals(5, rows.map { it.wallet }.toSet().size)
        assertEquals(30, rows.map { it.category }.toSet().size)
        // Khảo sát Bước 0 đếm cột thô (97 / 3) nên lệch ở dòng 995: mảnh ghi chú nằm ở cột I
        // và `__type__ = 2` bị đẩy sang cột K. Sau khi sửa lệch: 96 mã nợ, 4 dòng `__type__ = 2`.
        assertEquals(96, rows.count { it.transactionCode != null })
        assertEquals(4, rows.count { it.transactionType == "2" })
    }

    @Test
    fun `nhan cot theo ten header khong theo vi tri`() {
        val rows = listOf(
            SheetRow(1, listOf("Ghi Chú", "Ví", "Số Tiền", "Danh Mục", "Thời Gian")),
            SheetRow(2, listOf("Cà phê", "Tiền Mặt", "-25000", "Ăn Uống", "2026-01-02 08:00:00")),
        )
        val row = RecordRowMapper.map(rows).records.single().second
        assertEquals(-25_000L, row.amount)
        assertEquals("Tiền Mặt", row.wallet)
        assertEquals("Cà phê", row.note)
    }

    @Test(expected = RecordRowMapper.MissingColumnsException::class)
    fun `thieu cot bat buoc thi bao loi`() {
        RecordRowMapper.map(listOf(SheetRow(1, listOf("Thời Gian", "Ví")), SheetRow(2, listOf("x", "y"))))
    }

    @Test
    fun `dong sai du lieu vao danh sach can xem lai`() {
        val rows = listOf(
            SheetRow(1, RecordColumns.ORDER),
            SheetRow(2, listOf("không phải ngày", "-1000", "VND", "Tiền Mặt", "Ăn Uống")),
            SheetRow(3, listOf("2026-01-02 08:00:00", "-1000", "VND", "Tiền Mặt", "Ăn Uống", "0", null, null, null, null, "12")),
        )
        val result = RecordRowMapper.map(rows)
        assertEquals(listOf(2, 3), result.issues.map { it.rowNumber })
        assertTrue(result.records.isEmpty())
    }

    @Test
    fun `phan tich so tien va thoi gian dang so cua Excel`() {
        assertEquals(-639_000L, RecordRowMapper.parseAmount("-639000.0"))
        assertEquals(1_500_000L, RecordRowMapper.parseAmount("1.5E6"))
        assertEquals(-639_000L, RecordRowMapper.parseAmount("-639,000"))
        assertNull(RecordRowMapper.parseAmount("abc"))
        // 45293.5 = 2024-01-02 12:00 theo lịch Excel
        val millis = RecordRowMapper.parseTime("45293.5")
        assertEquals("2024-01-02 12:00:00", millis?.let(ExcelExporter::formatTime))
    }

    companion object {
        const val SAMPLE = "../finance_assist_records.xlsx"
    }
}
