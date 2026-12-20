package vn.smartfinance.data.excel

import vn.smartfinance.core.common.AppResult
import vn.smartfinance.data.io.DocumentStreams
import vn.smartfinance.data.io.ioCall
import vn.smartfinance.data.local.dao.AccountDao
import vn.smartfinance.data.local.dao.InvestmentDao
import vn.smartfinance.data.local.dao.TransactionDao
import vn.smartfinance.domain.model.ImportReport
import vn.smartfinance.domain.model.TransactionStatus
import vn.smartfinance.domain.repository.ExcelRepository
import java.io.OutputStream
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Sheet 1: mọi giao dịch CONFIRMED đúng 11 cột, `Thời Gian` dạng text như tệp gốc, `Số Tiền` định dạng `#,##0`.
 * Sheet 2–3: "Tài Khoản" và "Đầu Tư" ([HoldingsSheets], D98) để sao lưu/khôi phục được Tiết kiệm và Đầu tư.
 */
@Singleton
class ExcelExporter @Inject constructor(
    private val dao: TransactionDao,
    private val accounts: AccountDao,
    private val investments: InvestmentDao,
) {

    suspend fun export(profileId: Long, output: OutputStream): Int {
        val rows = dao.exportRows(profileId, TransactionStatus.CONFIRMED)
        val sheets = listOf(
            XlsxSheet(RecordColumns.SHEET_NAME, RecordColumns.ORDER, rows.asSequence().map(::toCells)),
            XlsxSheet(HoldingsSheets.ACCOUNTS, HoldingsSheets.ACCOUNT_HEADER, accounts.getByProfile(profileId).asSequence().map(HoldingsSheets::accountCells)),
            XlsxSheet(HoldingsSheets.INVESTMENTS, HoldingsSheets.INVESTMENT_HEADER, investments.getByProfile(profileId).asSequence().map(HoldingsSheets::investmentCells)),
        )
        XlsxWriter.write(output, sheets)
        return rows.size
    }

    companion object {
        internal fun toCells(row: RecordRow): List<XlsxCell?> = listOf(
            XlsxCell.Text(formatTime(row.timestamp)),
            XlsxCell.Number(row.amount, grouped = true),
            XlsxCell.Text(row.currency),
            XlsxCell.Text(row.wallet),
            XlsxCell.Text(row.category),
            XlsxCell.Number(if (row.excludeFromReport) 1 else 0),
            row.event?.let(XlsxCell::Text),
            row.note?.let(XlsxCell::Text),
            row.transactionCode?.let(XlsxCell::Text),
            row.transactionType?.let(XlsxCell::Text),
            row.person?.let(XlsxCell::Text),
        )

        internal fun formatTime(epochMillis: Long): String =
            RecordColumns.TIME_FORMAT.format(Instant.ofEpochMilli(epochMillis).atZone(RecordColumns.ZONE))
    }
}

class ExcelRepositoryImpl @Inject constructor(
    private val importer: ExcelImporter,
    private val exporter: ExcelExporter,
    private val streams: DocumentStreams,
) : ExcelRepository {

    override suspend fun importXlsx(profileId: Long, sourceUri: String): AppResult<ImportReport> =
        ioCall { importer.import(profileId, streams.openInput(sourceUri)) }

    override suspend fun exportXlsx(profileId: Long, targetUri: String): AppResult<Int> =
        ioCall { streams.openOutput(targetUri).use { exporter.export(profileId, it) } }
}
