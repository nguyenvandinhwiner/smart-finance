package vn.smartfinance.data.excel

import vn.smartfinance.data.local.entity.AccountEntity
import vn.smartfinance.data.local.entity.InvestmentEntity
import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.domain.model.AssetClass
import java.time.LocalDateTime

/**
 * Hai sheet phụ đi kèm bảng giao dịch 11 cột (D98): "Tài Khoản" (ví, sổ tiết kiệm: số dư đầu, lãi suất, kỳ hạn,
 * đáo hạn) và "Đầu Tư" (chứng khoán, vàng, crypto…). Số ghi nguyên dạng lưu trong DB để round-trip chính xác.
 * Tệp cũ không có hai sheet này vẫn nhập được như trước.
 */
object HoldingsSheets {
    const val ACCOUNTS = "Tài Khoản"
    const val INVESTMENTS = "Đầu Tư"

    private const val NAME = "Tên"
    private const val TYPE = "Loại"
    private const val INITIAL = "Số Dư Đầu"
    private const val CURRENCY = RecordColumns.CURRENCY
    private const val RATE = "Lãi Suất (phần vạn)"
    private const val TERM = "Kỳ Hạn (tháng)"
    private const val MATURITY = "Ngày Đáo Hạn"
    private const val ARCHIVED = "Lưu Trữ"
    private const val ORDER = "Thứ Tự"
    private const val CLASS = "Lớp Tài Sản"
    private const val SYMBOL = "Mã"
    private const val QUANTITY = "Số Lượng (×1.000.000)"
    private const val PRICE = "Giá Hiện Tại"
    private const val COST = "Giá Vốn"
    private const val START = "Ngày Bắt Đầu"
    private const val NOTE = RecordColumns.NOTE
    private const val UPDATED = "Cập Nhật Lúc"
    private const val PRICE_AT = "Giá Lấy Lúc"

    val ACCOUNT_HEADER = listOf(NAME, TYPE, INITIAL, CURRENCY, RATE, TERM, MATURITY, ARCHIVED, ORDER)
    val INVESTMENT_HEADER = listOf(CLASS, NAME, SYMBOL, QUANTITY, PRICE, COST, RATE, START, TERM, NOTE, UPDATED, PRICE_AT)

    fun accountCells(a: AccountEntity): List<XlsxCell?> = listOf(
        XlsxCell.Text(a.name), XlsxCell.Text(a.type.name), XlsxCell.Number(a.initialBalance, grouped = true), XlsxCell.Text(a.currency),
        a.interestRateBps?.let { XlsxCell.Number(it.toLong()) }, a.termMonths?.let { XlsxCell.Number(it.toLong()) },
        a.maturityAt?.let(::time), XlsxCell.Number(if (a.archived) 1 else 0), XlsxCell.Number(a.sortOrder.toLong()),
    )

    fun investmentCells(i: InvestmentEntity): List<XlsxCell?> = listOf(
        XlsxCell.Text(i.assetClass.name), XlsxCell.Text(i.name), i.symbol?.let(XlsxCell::Text), XlsxCell.Number(i.quantityMicros),
        XlsxCell.Number(i.unitPrice, grouped = true), XlsxCell.Number(i.costBasis, grouped = true), XlsxCell.Number(i.interestRateBps.toLong()),
        time(i.startAt), XlsxCell.Number(i.termMonths.toLong()), i.note?.let(XlsxCell::Text), time(i.updatedAt), i.priceAt?.let(::time),
    )

    /** Dòng thiếu tên hoặc loại không hợp lệ bị bỏ qua (không làm hỏng cả lần nhập). */
    fun parseAccounts(rows: List<SheetRow>, profileId: Long): List<AccountEntity> = read(rows) { cell ->
        val name = cell(NAME)?.trim()?.takeIf(String::isNotEmpty) ?: return@read null
        val type = enumOrNull<AccountType>(cell(TYPE)) ?: return@read null
        AccountEntity(
            profileId = profileId, name = name, type = type, initialBalance = long(cell(INITIAL)) ?: 0,
            currency = cell(CURRENCY)?.trim()?.takeIf(String::isNotEmpty) ?: "VND",
            interestRateBps = long(cell(RATE))?.toInt(), termMonths = long(cell(TERM))?.toInt(), maturityAt = parseTime(cell(MATURITY)),
            color = null, icon = null, archived = long(cell(ARCHIVED)) == 1L, sortOrder = long(cell(ORDER))?.toInt() ?: 0,
        )
    }

    fun parseInvestments(rows: List<SheetRow>, profileId: Long, now: Long): List<InvestmentEntity> = read(rows) { cell ->
        val name = cell(NAME)?.trim()?.takeIf(String::isNotEmpty) ?: return@read null
        val cls = enumOrNull<AssetClass>(cell(CLASS)) ?: return@read null
        InvestmentEntity(
            profileId = profileId, assetClass = cls, name = name, quantityMicros = long(cell(QUANTITY))?.coerceAtLeast(0) ?: 0,
            unitPrice = long(cell(PRICE))?.coerceAtLeast(0) ?: 0, costBasis = long(cell(COST))?.coerceAtLeast(0) ?: 0,
            interestRateBps = long(cell(RATE))?.toInt() ?: 0, startAt = parseTime(cell(START)) ?: now,
            termMonths = long(cell(TERM))?.toInt() ?: 0, note = cell(NOTE)?.takeIf(String::isNotBlank),
            updatedAt = parseTime(cell(UPDATED)) ?: now, symbol = cell(SYMBOL)?.trim()?.takeIf(String::isNotEmpty),
            priceAt = parseTime(cell(PRICE_AT)),
        )
    }

    /** Tìm sheet theo tên, bỏ qua hoa/thường và khoảng trắng thừa. */
    fun find(sheets: Map<String, List<SheetRow>>, name: String): List<SheetRow>? =
        sheets.entries.firstOrNull { RecordColumns.normalize(it.key) == RecordColumns.normalize(name) }?.value

    /** Dòng đầu là header (cột tìm theo tên nên đổi thứ tự cột vẫn đọc được); dòng trống bị bỏ. */
    internal fun <T> read(rows: List<SheetRow>, map: ((String) -> String?) -> T?): List<T> {
        val header = rows.firstOrNull() ?: return emptyList()
        val index = header.cells.withIndex().mapNotNull { (i, v) -> v?.let { RecordColumns.normalize(it) to i } }.toMap()
        return rows.drop(1).filter { row -> row.cells.any { !it.isNullOrBlank() } }.mapNotNull { row ->
            map { column -> index[RecordColumns.normalize(column)]?.let(row.cells::getOrNull) }
        }
    }

    internal inline fun <reified E : Enum<E>> enumOrNull(raw: String?): E? =
        enumValues<E>().firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) }

    /** Ô số có thể đọc ra "1500000", "1500000.0" hoặc "1.5E6". */
    internal fun long(raw: String?): Long? = raw?.trim()?.toBigDecimalOrNull()?.toLong()

    internal fun time(epochMillis: Long) = XlsxCell.Text(ExcelExporter.formatTime(epochMillis))

    internal fun parseTime(raw: String?): Long? = raw?.trim()?.takeIf(String::isNotEmpty)?.let {
        runCatching { LocalDateTime.parse(it, RecordColumns.TIME_FORMAT).atZone(RecordColumns.ZONE).toInstant().toEpochMilli() }.getOrNull()
    }
}
