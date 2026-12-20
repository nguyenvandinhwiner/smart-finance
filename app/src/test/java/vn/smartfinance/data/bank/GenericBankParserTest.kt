package vn.smartfinance.data.bank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/** Mẫu chung (D96): ngân hàng chưa có quy tắc riêng vẫn được nhận, nhưng không nhận nhầm tin nhắn/quảng cáo. */
class GenericBankParserTest {
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private val catalog = ParserCatalog(BuiltInBankRules.ALL.map { RuleBasedParser(it, zone) }, RuleBasedParser(BuiltInBankRules.GENERIC, zone))
    private val posted = at(2026, 12, 18, 9, 31)

    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int, s: Int = 0) =
        LocalDateTime.of(y, mo, d, h, mi, s).atZone(zone).toInstant().toEpochMilli()

    private fun parse(pkg: String, title: String, text: String) = catalog.find(pkg, title, text)?.parse(title, text, posted)

    @Test fun `ngan hang chua ho tro, tien vao`() {
        val tx = parse(
            "com.vietinbank.ipay", "VietinBank iPay",
            "Biến động số dư\nTK 1010xxxx5678 | GD: +2,000,000VND | 18/12/2026 09:30 | SD: 5,000,000VND | ND: Luong thang 12",
        )!!
        assertEquals("generic", tx.bankId)
        assertEquals(2_000_000L, tx.amount)
        assertEquals(at(2026, 12, 18, 9, 30), tx.timestamp)
        assertEquals("5678", tx.accountHint)
        assertEquals("Luong thang 12", tx.message)
    }

    @Test fun `ngan hang chua ho tro, tien ra co dau cham va gio dang dd-MM-yyyy`() {
        val tx = parse(
            "vn.cake.app", "Cake",
            "Tài khoản 0123xxx890 - 150.000 đ lúc 18-12-2026 09:15:30. Số dư 850.000 đ. Nội dung: Thanh toan QR",
        )!!
        assertEquals(-150_000L, tx.amount)
        assertEquals(at(2026, 12, 18, 9, 15, 30), tx.timestamp)
        assertEquals("Thanh toan QR", tx.message)
    }

    @Test fun `so tien co phan le va VND dung truoc`() {
        assertEquals(500_000L, parse("com.example.bank", "Bank", "Số tiền: + VND 500,000.00. Số dư: VND 1,000,000")!!.amount)
    }

    @Test fun `quy tac rieng van duoc uu tien`() {
        val tx = parse("com.mbmobile", "Thông báo", "TK 03xxx123|GD: +500,000VND 18/12/26 09:30 |SD: 1,234,567VND|ND: an trua")!!
        assertEquals("mbbank", tx.bankId)
    }

    @Test fun `khong nhan nham tin nhan, quang cao, OTP`() {
        val bank = "TK 1010xxxx5678 GD: +2,000,000VND SD: 5,000,000VND"
        assertNull(parse("com.zing.zalo", "Mẹ", bank))
        assertNull(parse("com.example.shop", "Shop", "Ưu đãi giảm 50.000đ, số dư điểm của bạn: 1.200"))
        assertNull(parse("com.example.bank", "Bank", "Mã OTP 123456 để xác thực. Không chia sẻ. Số dư hiện tại 1,000,000 VND"))
        assertNull(parse("com.example.bank", "Bank", "Bạn đã nhận +2,000,000 VND")) // không có "số dư"
    }

    @Test fun `thong bao cu bi dang lai giu gio goc de chong trung`() {
        val original = at(2026, 12, 17, 1, 10)
        val repostedAt = at(2026, 12, 18, 20, 7) // khởi động lại máy: app Tin nhắn đăng lại thông báo hôm trước
        val time = BankText.eventTime(original, repostedAt)
        assertEquals(original, time)
        val text = "ACB: TK 12345678(VND) - 120,000 luc 01:10 17/12/2026. So du 4,795,000. GD: Thanh toan QR"
        val tx = catalog.find("com.google.android.apps.messaging", "ACB", text)!!.parse("ACB", text, time)!!
        assertEquals(original, tx.timestamp)
        assertEquals(repostedAt, BankText.eventTime(0, repostedAt)) // app không đặt `when`
        assertEquals(repostedAt, BankText.eventTime(repostedAt + 60_000, repostedAt)) // `when` ở tương lai
    }

    @Test fun `loc nhanh theo goi app`() {
        assertTrue(catalog.watches("com.vietinbank.ipay"))
        assertFalse(catalog.watches("com.facebook.orca"))
        val noFallback = ParserCatalog(BuiltInBankRules.ALL.map { RuleBasedParser(it, zone) })
        assertFalse(noFallback.watches("com.vietinbank.ipay"))
        assertTrue(noFallback.watches("com.mbmobile"))
    }

    @Test fun `ngan hang da biet theo goi app hoac nguoi gui SMS`() {
        assertTrue(catalog.isKnownBank("com.mbmobile", "Thông báo"))
        assertTrue(catalog.isKnownBank("com.google.android.apps.messaging", "Vietcombank"))
        assertFalse(catalog.isKnownBank("com.google.android.apps.messaging", "Mẹ"))
        assertFalse(catalog.isKnownBank("com.vietinbank.ipay", "VietinBank"))
    }
}
