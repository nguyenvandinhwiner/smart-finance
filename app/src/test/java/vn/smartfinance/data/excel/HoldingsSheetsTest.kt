package vn.smartfinance.data.excel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import vn.smartfinance.data.local.entity.AccountEntity
import vn.smartfinance.data.local.entity.InvestmentEntity
import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.domain.model.AssetClass
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/** Sheet "Tài Khoản" + "Đầu Tư" (D98): xuất rồi nhập lại giữ nguyên Tiết kiệm và Đầu tư. */
class HoldingsSheetsTest {
    private val t = 1_797_599_238_000L // tròn giây: tệp lưu đến giây

    private val accounts = listOf(
        AccountEntity(
            id = 7, profileId = 1, name = "Tiền mặt", type = AccountType.WALLET, initialBalance = 1_500_000, currency = "VND",
            interestRateBps = null, termMonths = null, maturityAt = null, color = "#fff", icon = "cash", archived = false, sortOrder = 0,
        ),
        AccountEntity(
            id = 8, profileId = 1, name = "Sổ VCB 12 tháng", type = AccountType.SAVING, initialBalance = 50_000_000, currency = "VND",
            interestRateBps = 650, termMonths = 12, maturityAt = t, color = null, icon = null, archived = true, sortOrder = 3,
        ),
    )

    private val investments = listOf(
        InvestmentEntity(
            id = 3, profileId = 1, assetClass = AssetClass.CRYPTO, name = "Bitcoin", quantityMicros = 2_500, unitPrice = 2_500_000_000,
            costBasis = 5_000_000, interestRateBps = 0, startAt = t - 86_400_000, termMonths = 0, note = "ví lạnh & <sàn>",
            updatedAt = t, symbol = "BTC", priceAt = t,
        ),
        InvestmentEntity(
            id = 4, profileId = 1, assetClass = AssetClass.GOLD, name = "Vàng SJC", quantityMicros = 2_000_000, unitPrice = 8_500_000,
            costBasis = 16_000_000, interestRateBps = 0, startAt = t, termMonths = 0, note = null, updatedAt = t,
        ),
    )

    private fun export(withHoldings: Boolean): ByteArray = ByteArrayOutputStream().also { out ->
        val records = XlsxSheet(RecordColumns.SHEET_NAME, RecordColumns.ORDER, emptySequence())
        val extra = if (!withHoldings) emptyList() else listOf(
            XlsxSheet(HoldingsSheets.ACCOUNTS, HoldingsSheets.ACCOUNT_HEADER, accounts.asSequence().map(HoldingsSheets::accountCells)),
            XlsxSheet(HoldingsSheets.INVESTMENTS, HoldingsSheets.INVESTMENT_HEADER, investments.asSequence().map(HoldingsSheets::investmentCells)),
        )
        XlsxWriter.write(out, listOf(records) + extra)
    }.toByteArray()

    @Test fun `xuat roi nhap lai giu nguyen tai khoan va dau tu`() {
        val sheets = XlsxReader.readSheets(ByteArrayInputStream(export(withHoldings = true)))
        assertEquals(listOf(RecordColumns.SHEET_NAME, HoldingsSheets.ACCOUNTS, HoldingsSheets.INVESTMENTS), sheets.keys.toList())
        assertEquals(RecordColumns.ORDER, sheets.values.first().first().cells)
        val back = HoldingsSheets.parseAccounts(HoldingsSheets.find(sheets, "tài khoản")!!, profileId = 2)
        assertEquals(accounts.map { it.copy(id = 0, profileId = 2, color = null, icon = null) }, back)
        val inv = HoldingsSheets.parseInvestments(HoldingsSheets.find(sheets, HoldingsSheets.INVESTMENTS)!!, profileId = 2, now = 0)
        assertEquals(investments.map { it.copy(id = 0, profileId = 2) }, inv)
    }

    @Test fun `tep cu chi co sheet giao dich van doc duoc`() {
        val sheets = XlsxReader.readSheets(ByteArrayInputStream(export(withHoldings = false)))
        assertEquals(1, sheets.size)
        assertNull(HoldingsSheets.find(sheets, HoldingsSheets.ACCOUNTS))
        assertEquals(RecordColumns.ORDER, XlsxReader.readFirstSheet(ByteArrayInputStream(export(withHoldings = true))).first().cells)
    }

    @Test fun `bo qua dong thieu ten hoac loai la, doc duoc so dang thap phan`() {
        val header = SheetRow(1, HoldingsSheets.INVESTMENT_HEADER)
        val rows = listOf(
            header,
            SheetRow(2, listOf("STOCK", "FPT", "FPT", "1.0E8", "95000.0", "9000000")),
            SheetRow(3, listOf("BOND", "Trái phiếu")),
            SheetRow(4, listOf("GOLD", " ")),
            SheetRow(5, listOf(null, null)),
        )
        val parsed = HoldingsSheets.parseInvestments(rows, profileId = 1, now = 42)
        assertEquals(1, parsed.size)
        assertEquals(Triple(100_000_000L, 95_000L, 9_000_000L), parsed.single().let { Triple(it.quantityMicros, it.unitPrice, it.costBasis) })
        assertEquals(42L, parsed.single().startAt)
    }
}
