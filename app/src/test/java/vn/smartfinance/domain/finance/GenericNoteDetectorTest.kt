package vn.smartfinance.domain.finance

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GenericNoteDetectorTest {
    @Test fun `generic transfer messages need a note`() {
        listOf(
            null, "", "chuyen tien", "Chuyển khoản", "CK", "Thanh toan QR", "thanh toán qr",
            "NGUYEN VAN A chuyen tien", "NGUYEN VAN A CHUYEN TIEN", "chuyen tien cho Nam", "123456 CK",
        ).forEach { assertTrue("'$it' phải là chung chung", GenericNoteDetector.isGeneric(it)) }
    }

    @Test fun `meaningful messages are kept`() {
        listOf("tiền ăn trưa", "thanh toan tien dien thang 12", "tra no thang 11", "mua sach", "Luong thang 12")
            .forEach { assertFalse("'$it' có nghĩa", GenericNoteDetector.isGeneric(it)) }
    }

    @Test fun `counterparty name is not counted as content`() {
        assertTrue(GenericNoteDetector.isGeneric("Le Van C", counterparty = "LÊ VĂN C"))
        assertFalse(GenericNoteDetector.isGeneric("tien nha", counterparty = "Le Van C"))
    }
}
