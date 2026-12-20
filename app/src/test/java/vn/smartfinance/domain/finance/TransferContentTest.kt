package vn.smartfinance.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TransferContentTest {
    @Test fun `same transfer written by app, SMS and receipt is the same content`() {
        val app = "MBVCB.12345678.an trua.CT tu 0123456789 NGUYEN VAN A"
        val sms = "an trua — NGUYEN VAN A"
        val receipt = "Ăn trưa — Nguyễn Văn A"
        assertFalse(TransferContent.differs(app, sms))
        assertFalse(TransferContent.differs(sms, receipt))
        assertFalse(TransferContent.differs("Thanh toan QR cafe", "cafe sang — QUAN CAFE"))
    }

    @Test fun `different recipient or message is a different transfer`() {
        assertTrue(TransferContent.differs("chuyen tien — NGUYEN VAN A", "chuyen tien — TRAN THI B"))
        assertTrue(TransferContent.differs("an trua — NGUYEN VAN A", "tien nha — NGUYEN VAN A"))
        assertTrue(TransferContent.differs("NGUYEN VAN A chuyen tien", "NGUYEN VAN B chuyen tien"))
    }

    @Test fun `generic or empty content cannot tell transfers apart`() {
        assertFalse(TransferContent.differs("Thanh toan QR", "Chuyen khoan"))
        assertFalse(TransferContent.differs(null, "an trua"))
        assertFalse(TransferContent.differs("FT2612345678 ND 0901234567", "an trua"))
    }

    @Test fun `tokens drop accents, codes with digits and banking words`() {
        assertEquals(setOf("an", "trua", "nguyen", "van", "a"), TransferContent.tokens("ND: Ăn trưa FT123 CT tu 0123 NGUYỄN VĂN A"))
    }
}
