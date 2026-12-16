package vn.smartfinance.data.bank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.smartfinance.core.common.AppResult
import java.io.File
import java.time.ZoneId

/** Nạp quy tắc JSON (assets + từ xa): thêm ngân hàng mới không cần sửa code. */
class BankRulesLoaderTest {
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")

    private fun load(raw: String): List<BankRule> =
        (BankRulesLoader.parse(raw) as AppResult.Success).data

    @Test fun `bundled assets file is valid and adds new banks`() {
        val rules = load(File("src/main/assets/bank_rules.json").readText())
        assertTrue(rules.map { it.bankId }.containsAll(listOf("vpbank", "tpbank", "sacombank", "agribank")))
        val catalog = ParserCatalog.merge(BuiltInBankRules.ALL.map { RuleBasedParser(it, zone) }, rules.map { RuleBasedParser(it, zone) })
        val text = "TK 12345678|GD: -150,000VND|17/12/2026 10:15|SD: 500,000VND|ND: mua sach"
        val tx = catalog.find("com.vnpay.vpbankonline", "VPBank", text)!!.parse("VPBank", text, 0L)!!
        assertEquals(-150_000L, tx.amount)
        assertEquals("mua sach", tx.message)
        val tp = "TK: xxxx1234\nPS:-45.000VND\nSD: 1.000.000VND\nND: an sang"
        assertEquals(-45_000L, catalog.find("com.google.android.apps.messaging", "TPBank", tp)!!.parse("TPBank", tp, 0L)!!.amount)
    }

    @Test fun `remote rule with same bankId overrides built-in parser`() {
        val json = """
            {"version":2,"rules":[{"bankId":"mbbank","displayName":"MBBank v2","packageNames":["com.mbmobile"],
             "amountPattern":"So tien (?<sign>[+-])(?<amount>[\\d.,]+)","messagePattern":"Noi dung: (?<msg>.+)"}]}
        """.trimIndent()
        val catalog = ParserCatalog.merge(BuiltInBankRules.ALL.map(::RuleBasedParser), load(json).map(::RuleBasedParser))
        val text = "Số tiền +70.000\nNội dung: tra tien"
        val parser = catalog.find("com.mbmobile", "MB", text)!!
        assertEquals("MBBank v2", parser.displayName)
        assertEquals(70_000L, parser.parse("MB", text, 0L)!!.amount)
        assertEquals(1, catalog.parsers.count { it.bankId == "mbbank" })
    }

    @Test fun `invalid rule files are rejected`() {
        val badRegex = """{"rules":[{"bankId":"abc","displayName":"A","packageNames":["a"],"amountPattern":"(?<amount>[0-9"}]}"""
        val noAmountGroup = """{"rules":[{"bankId":"abc","displayName":"A","packageNames":["a"],"amountPattern":"\\d+"}]}"""
        val noSource = """{"rules":[{"bankId":"abc","displayName":"A","amountPattern":"(?<amount>\\d+)"}]}"""
        listOf(badRegex, noAmountGroup, noSource, "not json").forEach {
            assertTrue(it, BankRulesLoader.parse(it) is AppResult.Failure)
        }
    }

    @Test fun `message cleaner removes reference codes and long digit runs`() {
        assertEquals("NGUYEN VAN A chuyen tien", BankText.cleanMessage("MBVCB.1234567.890123.NGUYEN VAN A chuyen tien.CT tu 0071000123456 NGUYEN VAN A toi 0312345678 MB"))
        assertEquals("tra tien thang 12", BankText.cleanMessage("tra tien thang 12 FT2635112345"))
        assertEquals(null, BankText.cleanMessage(" 123456789 "))
        assertEquals("Duong", BankText.fold("Đường"))
    }
}
