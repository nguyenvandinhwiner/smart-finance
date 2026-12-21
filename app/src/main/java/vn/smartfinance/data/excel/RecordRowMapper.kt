package vn.smartfinance.data.excel

import vn.smartfinance.domain.model.ImportIssue
import java.math.BigDecimal
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Kết quả ánh xạ sheet: các dòng hợp lệ (kèm số dòng Excel), số dòng đã sửa lệch cột và dòng lỗi. */
data class MappedSheet(
    val records: List<Pair<Int, RecordRow>>,
    val repairedRows: Int,
    val issues: List<ImportIssue>,
)

/**
 * Chuyển dòng thô của sheet thành [RecordRow] — Kotlin thuần, không phụ thuộc DB.
 * - Nhận cột theo TÊN header (bỏ qua cột thừa như cột `L` trống của tệp mẫu).
 * - Dòng lệch cột (ghi chú chứa dấu phẩy bị tách sang ô bên phải): gộp lại phần ghi chú và
 *   dịch các cột sau về đúng chỗ; nếu sau khi sửa vẫn sai kiểu → đưa vào [MappedSheet.issues].
 */
object RecordRowMapper {

    class MissingColumnsException(val missing: List<String>) :
        IllegalArgumentException("Thiếu cột bắt buộc: ${missing.joinToString()}")

    fun map(rows: List<SheetRow>): MappedSheet {
        val headerRow = rows.firstOrNull { row -> row.cells.any { !it.isNullOrBlank() } }
            ?: return MappedSheet(emptyList(), 0, emptyList())
        val columns = headerIndex(headerRow)
        val lastHeader = headerRow.cells.indexOfLast { !it.isNullOrBlank() }
        val records = ArrayList<Pair<Int, RecordRow>>()
        val issues = ArrayList<ImportIssue>()
        var repaired = 0
        rows.filter { it.number > headerRow.number && it.cells.any { c -> !c.isNullOrBlank() } }
            .forEach { row ->
                val (cells, wasShifted) = realign(row.cells, columns, lastHeader)
                when (val parsed = parse(cells, columns)) {
                    is Parsed.Ok -> {
                        records.add(row.number to parsed.record)
                        if (wasShifted) repaired++
                    }
                    is Parsed.Error -> issues.add(ImportIssue(row.number, parsed.reason))
                }
            }
        return MappedSheet(records, repaired, issues)
    }

    private fun headerIndex(header: SheetRow): Map<String, Int> {
        val byName = header.cells.withIndex()
            .filter { !it.value.isNullOrBlank() }
            .associate { RecordColumns.normalize(it.value.orEmpty()) to it.index }
        val result = RecordColumns.ORDER.mapNotNull { name ->
            byName[RecordColumns.normalize(name)]?.let { name to it }
        }.toMap()
        val missing = RecordColumns.REQUIRED.filterNot { it in result }
        if (missing.isNotEmpty()) throw MissingColumnsException(missing)
        return result
    }

    /** Phát hiện dữ liệu tràn sang cột không có header; gộp ô ghi chú bị tách. */
    private fun realign(cells: List<String?>, columns: Map<String, Int>, lastHeader: Int): Pair<List<String?>, Boolean> {
        val lastFilled = cells.indexOfLast { !it.isNullOrBlank() }
        val shift = lastFilled - lastHeader
        val noteIndex = columns[RecordColumns.NOTE]
        if (shift <= 0 || noteIndex == null) return cells to false
        val fixed = cells.toMutableList().apply { while (size <= lastFilled) add(null) }
        val noteParts = (noteIndex..noteIndex + shift).map { cells.getOrNull(it).orEmpty() }
        val moved = columns.values.filter { it > noteIndex }.sorted()
        moved.forEach { fixed[it] = cells.getOrNull(it + shift) }
        fixed[noteIndex] = noteParts.joinToString(",")
        for (i in lastHeader + 1..lastFilled) fixed[i] = null
        return fixed to true
    }

    private sealed interface Parsed {
        data class Ok(val record: RecordRow) : Parsed
        data class Error(val reason: String) : Parsed
    }

    private fun parse(cells: List<String?>, columns: Map<String, Int>): Parsed {
        fun cell(name: String): String? = columns[name]?.let { cells.getOrNull(it) }?.trim()?.takeIf { it.isNotEmpty() }

        val timestamp = cell(RecordColumns.TIME)?.let(::parseTime) ?: return Parsed.Error("Thời gian không hợp lệ")
        val amount = cell(RecordColumns.AMOUNT)?.let(::parseAmount) ?: return Parsed.Error("Số tiền không hợp lệ")
        val wallet = cell(RecordColumns.WALLET) ?: return Parsed.Error("Thiếu tên ví")
        val category = cell(RecordColumns.CATEGORY) ?: return Parsed.Error("Thiếu danh mục")
        val code = cell(RecordColumns.TRANSACTION)?.let(::normalizeCode)
        val type = cell(RecordColumns.TYPE)?.let(::normalizeCode)
        val person = cell(RecordColumns.PERSON)
        if (code != null && !code.isNumeric()) return Parsed.Error("Cột __transaction__ lệch dữ liệu")
        if (type != null && !type.isNumeric()) return Parsed.Error("Cột __type__ lệch dữ liệu")
        if (person != null && person.isNumeric()) return Parsed.Error("Cột __person__ chứa số — dòng lệch cột")
        return Parsed.Ok(
            RecordRow(
                timestamp = timestamp,
                amount = amount,
                currency = cell(RecordColumns.CURRENCY) ?: "VND",
                wallet = wallet,
                category = category,
                excludeFromReport = cell(RecordColumns.EXCLUDE).isTruthy(),
                event = cell(RecordColumns.EVENT),
                note = columns[RecordColumns.NOTE]?.let { cells.getOrNull(it) }?.takeIf { it.isNotBlank() },
                transactionCode = code,
                transactionType = type,
                person = person,
            ),
        )
    }

    private val TIME_PATTERNS = listOf(
        RecordColumns.TIME_FORMAT,
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"),
        DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss"),
        DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"),
    )

    /** Nhận chuỗi `yyyy-MM-dd HH:mm:ss` (chuẩn) hoặc số ngày kiểu Excel nếu ô bị đổi sang Date. */
    internal fun parseTime(raw: String): Long? {
        TIME_PATTERNS.forEach { format ->
            runCatching { LocalDateTime.parse(raw, format) }.getOrNull()?.let {
                return it.atZone(RecordColumns.ZONE).toInstant().toEpochMilli()
            }
        }
        val serial = raw.toBigDecimalOrNull() ?: return null
        if (serial < BigDecimal.ONE) return null
        val millis = serial.subtract(BigDecimal(EXCEL_EPOCH_OFFSET_DAYS)).multiply(BigDecimal(DAY_MILLIS)).toLong()
        val local = LocalDateTime.ofEpochSecond(Math.floorDiv(millis, 1000L), 0, java.time.ZoneOffset.UTC)
        return local.atZone(RecordColumns.ZONE).toInstant().toEpochMilli()
    }

    /** Số tiền nguyên (VND). Chấp nhận "-639000", "-639000.0", "1.5E6" và dạng có dấu phân cách "-639,000". */
    internal fun parseAmount(raw: String): Long? {
        val compact = raw.replace(" ", "").replace(" ", "")
        compact.toBigDecimalOrNull()?.let { return runCatching { it.setScale(0, java.math.RoundingMode.HALF_UP).longValueExact() }.getOrNull() }
        if (!compact.matches(Regex("^-?\\d{1,3}([.,]\\d{3})+$"))) return null
        return compact.replace(",", "").replace(".", "").toLongOrNull()
    }

    /** "1234567890.0" (ô số) → "1234567890" để round-trip giữ nguyên mã gốc. */
    private fun normalizeCode(raw: String): String = raw.removeSuffix(".0")

    private fun String.isNumeric() = isNotEmpty() && all { it.isDigit() }

    private fun String?.isTruthy() = this == "1" || this == "1.0" || equals("true", ignoreCase = true)

    private const val EXCEL_EPOCH_OFFSET_DAYS = 25569 // 1970-01-01 tính theo số ngày của Excel
    private const val DAY_MILLIS = 86_400_000L
}
