package vn.smartfinance.data.ocr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import vn.smartfinance.domain.model.TransactionSource
import java.time.LocalDateTime
import java.time.ZoneId

class ReceiptTextParserTest {
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private val parser = ReceiptTextParser(zone)
    private val fallback = 1_700_000_000_000L

    @Test fun `outgoing transfer receipt`() {
        val text = """
            Chuyển khoản thành công
            -150,000 VND
            Một trăm năm mươi nghìn đồng
            Người nhận
            NGUYEN VAN B
            Ngân hàng nhận
            Vietcombank
            Nội dung
            Tra tien an trua
            Thời gian
            10:15 - 17/12/2026
            Mã giao dịch
            FT2635112345
        """.trimIndent()
        val tx = parser.parse(text, fallback)!!
        assertEquals(-150_000L, tx.amount)
        assertEquals("NGUYEN VAN B", tx.counterparty)
        assertEquals("Tra tien an trua", tx.message)
        assertEquals(LocalDateTime.of(2026, 12, 17, 10, 15).atZone(zone).toInstant().toEpochMilli(), tx.timestamp)
        assertEquals(TransactionSource.OCR, tx.source)
        assertNull(tx.bankId)
    }

    @Test fun `incoming receipt with labelled amount on next line`() {
        val text = "Nhận tiền thành công\nSố tiền\n+2.000.000 đ\nNgười chuyển: TRAN THI C\nLời nhắn: tra no thang 11"
        val tx = parser.parse(text, fallback)!!
        assertEquals(2_000_000L, tx.amount)
        assertEquals("TRAN THI C", tx.counterparty)
        assertEquals("tra no thang 11", tx.message)
        assertEquals(fallback, tx.timestamp)
    }

    @Test fun `chat bubble with wrapped amount and inline labels`() {
        // Văn bản OCR thật từ ảnh chụp bong bóng tin nhắn trên máy ảo: số và đơn vị bị ngắt dòng.
        val text = "Chuyển khoản thành công. Số tiền: -75,000\nVND. Người nhận: TRAN VAN D. Nội dung:\nmua thuoc cam\n1:11 AM"
        val tx = parser.parse(text, fallback)!!
        assertEquals(-75_000L, tx.amount)
        assertEquals("TRAN VAN D", tx.counterparty)
        assertEquals("mua thuoc cam", tx.message)
    }

    @Test fun `ordinary screenshots are ignored`() {
        assertNull(parser.parse("Tin nhắn\nHẹn gặp lúc 10:15 nhé\n50.000đ tiền taxi", fallback))
        assertNull(parser.parse("Giao dịch thành công", fallback))
    }
}
