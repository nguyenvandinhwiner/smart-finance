package vn.smartfinance.data.bank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.smartfinance.domain.finance.GenericNoteDetector
import vn.smartfinance.domain.model.CapturedTransaction
import java.time.LocalDateTime
import java.time.ZoneId

/** Mẫu thông báo/SMS biến động số dư của các ngân hàng/ví có sẵn. */
class BankParsersTest {
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private val catalog = ParserCatalog(BuiltInBankRules.ALL.map { RuleBasedParser(it, zone) })
    private val posted = at(2026, 12, 17, 10, 15, 42)

    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int, s: Int = 0) =
        LocalDateTime.of(y, mo, d, h, mi, s).atZone(zone).toInstant().toEpochMilli()

    private fun parse(pkg: String, title: String, text: String): CapturedTransaction {
        val parser = catalog.find(pkg, title, text)
        assertNotNull("Không tìm thấy parser cho $pkg", parser)
        return requireNotNull(parser!!.parse(title, text, posted))
    }

    // ---------- MBBank ----------
    @Test fun `MBBank incoming transfer with reference code`() {
        val tx = parse(
            "com.mbmobile", "Thông báo biến động số dư",
            "TK 03xxx123|GD: +500,000VND 17/12/26 10:15 |SD: 1,234,567VND|ND: MBVCB.12345678.123456.NGUYEN VAN A chuyen tien.CT tu 0071000123456 NGUYEN VAN A toi 0312345678 MB",
        )
        assertEquals("mbbank", tx.bankId)
        assertEquals(500_000L, tx.amount)
        assertEquals(at(2026, 12, 17, 10, 15), tx.timestamp)
        assertEquals("x123", tx.accountHint)
        assertEquals("NGUYEN VAN A chuyen tien", tx.message)
        assertTrue(GenericNoteDetector.isGeneric(tx.message, tx.counterparty))
    }

    @Test fun `MBBank outgoing payment keeps meaningful note`() {
        val tx = parse(
            "com.mbmobile", "Thông báo biến động số dư",
            "TK 03xxx123|GD: -150,000VND 17/12/26 09:05 |SD: 1,084,567VND|ND: thanh toan tien dien thang 12",
        )
        assertEquals(-150_000L, tx.amount)
        assertEquals(at(2026, 12, 17, 9, 5), tx.timestamp)
        assertEquals("thanh toan tien dien thang 12", tx.message)
        assertFalse(GenericNoteDetector.isGeneric(tx.message))
    }

    // ---------- VIB ----------
    @Test fun `VIB app notification outgoing QR payment`() {
        val tx = parse(
            "com.vib.myvib2", "MyVIB",
            "Biến động số dư\nTK 0123xxxx4567: -200,000 VND lúc 17/12/2026 10:15. Số dư: 1,000,000 VND. ND: Thanh toan QR",
        )
        assertEquals("vib", tx.bankId)
        assertEquals(-200_000L, tx.amount)
        assertEquals(at(2026, 12, 17, 10, 15), tx.timestamp)
        assertEquals("4567", tx.accountHint)
        assertEquals("Thanh toan QR", tx.message)
        assertTrue(GenericNoteDetector.isGeneric(tx.message))
    }

    @Test fun `VIB SMS is routed by sender name`() {
        val tx = parse(
            "com.google.android.apps.messaging", "VIB",
            "TK 0123xxxx4567: +3,500,000 VND luc 17/12/2026 08:00. So du: 4,500,000 VND. ND: Luong thang 12",
        )
        assertEquals(3_500_000L, tx.amount)
        assertEquals("Luong thang 12", tx.message)
    }

    // ---------- ACB ----------
    @Test fun `ACB SMS incoming with time before date`() {
        val tx = parse(
            "com.google.android.apps.messaging", "ACB",
            "ACB: TK 12345678(VND) + 1,000,000 luc 10:15 17/12/2026. So du 5,000,000. GD: NGUYEN VAN A CHUYEN TIEN",
        )
        assertEquals("acb", tx.bankId)
        assertEquals(1_000_000L, tx.amount)
        assertEquals(at(2026, 12, 17, 10, 15), tx.timestamp)
        assertEquals("5678", tx.accountHint)
        assertTrue(GenericNoteDetector.isGeneric(tx.message))
    }

    @Test fun `ACB app outgoing with note`() {
        val tx = parse(
            "mobile.acb.com.vn", "ACB ONE",
            "TK 12345678(VND) - 85,000 luc 12:30 17/12/2026. So du 4,915,000. GD: tien com trua",
        )
        assertEquals(-85_000L, tx.amount)
        assertEquals("tien com trua", tx.message)
        assertFalse(GenericNoteDetector.isGeneric(tx.message))
    }

    // ---------- MoMo ----------
    @Test fun `MoMo receive money with sender and message`() {
        val tx = parse(
            "com.mservice.momotransfer", "Nhận tiền thành công",
            "Bạn vừa nhận được 50.000đ từ NGUYỄN VĂN A. Lời nhắn: tiền ăn trưa",
        )
        assertEquals("momo", tx.bankId)
        assertEquals(50_000L, tx.amount)
        assertEquals(posted, tx.timestamp)
        assertEquals("NGUYỄN VĂN A", tx.counterparty)
        assertEquals("tiền ăn trưa", tx.message)
        assertFalse(GenericNoteDetector.isGeneric(tx.message, tx.counterparty))
    }

    @Test fun `MoMo incoming direction ignores words inside the message`() {
        val tx = parse(
            "com.mservice.momotransfer", "Nhận tiền thành công",
            "Bạn vừa nhận được 200.000đ từ LÊ C. Lời nhắn: chuyen tien",
        )
        assertEquals(200_000L, tx.amount)
        assertTrue(GenericNoteDetector.isGeneric(tx.message, tx.counterparty))
    }

    @Test fun `MoMo transfer out and merchant payment are negative`() {
        val transfer = parse(
            "com.mservice.momotransfer", "Chuyển tiền thành công",
            "Bạn đã chuyển 100.000đ đến TRẦN THỊ B. Lời nhắn: chuyen tien",
        )
        assertEquals(-100_000L, transfer.amount)
        assertEquals("TRẦN THỊ B", transfer.counterparty)
        val payment = parse("com.mservice.momotransfer", "Thanh toán thành công", "Bạn đã thanh toán 35.000đ cho Highlands Coffee.")
        assertEquals(-35_000L, payment.amount)
        assertEquals("Highlands Coffee", payment.counterparty)
        assertNull(payment.message)
    }

    @Test fun `MoMo promotion is ignored`() {
        assertNull(catalog.find("com.mservice.momotransfer", "Ưu đãi 50% cho bạn", "Nhập mã giảm 20.000đ khi thanh toán hoá đơn"))
    }

    // ---------- Các ngân hàng/ví khác ----------
    @Test fun `Vietcombank Techcombank BIDV ZaloPay samples`() {
        val vcb = parse(
            "com.VCB", "Vietcombank",
            "Số dư TK VCB 0071000123456 +1,000,000 VND lúc 17-12-2026 10:15:30. Số dư 5,000,000 VND. Ref MBVCB.1234567.NGUYEN VAN A chuyen tien",
        )
        assertEquals(1_000_000L, vcb.amount)
        assertEquals(at(2026, 12, 17, 10, 15, 30), vcb.timestamp)
        assertEquals("NGUYEN VAN A chuyen tien", vcb.message)

        val tcb = parse("vn.com.techcombank.bb.app", "Techcombank", "TK 1903xxxx1234\nSố tiền: -150,000 VND\nSố dư: 2,000,000 VND\nNội dung: thanh toan QR")
        assertEquals(-150_000L, tcb.amount)
        assertEquals("thanh toan QR", tcb.message)

        val bidv = parse("com.vnpay.bidv", "BIDV", "TK1234567890 tai BIDV +500,000VND vao 10:15 17/12/2026. So du:1,000,000VND. ND: tra tien nha")
        assertEquals(500_000L, bidv.amount)
        assertEquals("tra tien nha", bidv.message)

        val zalo = parse("vn.com.vng.zalopay", "ZaloPay", "Bạn đã nhận 100.000đ từ Nguyễn Văn A. Lời nhắn: tiền cafe")
        assertEquals(100_000L, zalo.amount)
        assertEquals("Nguyễn Văn A", zalo.counterparty)
    }

    @Test fun `unknown package and unknown SMS sender are not parsed`() {
        assertNull(catalog.find("com.example.game", "MBBank", "GD: +500,000VND"))
        assertNull(catalog.find("com.google.android.apps.messaging", "Mẹ", "TK 123 GD: +500,000VND"))
        assertFalse(catalog.watches("com.example.game"))
        assertTrue(catalog.watches("com.mbmobile"))
    }

    @Test fun `time far from posting time falls back to posted time`() {
        val tx = parse("com.mbmobile", "MB", "TK 03xxx123|GD: +10,000VND 01/01/25 10:15 |SD: 1VND|ND: hoan tien")
        assertEquals(posted, tx.timestamp)
    }
}
