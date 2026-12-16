package vn.smartfinance.core.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PiiMaskerTest {

    @Test fun `masks account number but keeps transaction amount`() {
        val out = PiiMasker.mask("TK 0123456789012 -500,000VND luc 10:20. ND: an trua").text
        assertFalse(out.contains("0123456789012"))
        assertTrue(out.contains("500,000VND"))
        assertTrue(out.contains("an trua"))
    }

    @Test fun `masks balance with Vietnamese diacritics and unaccented form`() {
        val a = PiiMasker.mask("GD: -85,000VND. Số dư: 12.345.678đ").text
        val b = PiiMasker.mask("TK x1234 +250,000 SD: 3,250,000 VND").text
        assertFalse(a.contains("12.345.678"))
        assertTrue(a.contains("[BALANCE]"))
        assertFalse(b.contains("3,250,000"))
        assertTrue(b.contains("+250,000"))
    }

    @Test fun `masks card numbers keeping last four digits`() {
        val out = PiiMasker.mask("The 4111 1111 1111 1234 thanh toan, the khac ****5678").text
        assertFalse(out.contains("4111"))
        assertTrue(out.contains("[CARD_1234]"))
        assertTrue(out.contains("[CARD_5678]"))
    }

    @Test fun `masks transaction reference codes`() {
        val out = PiiMasker.mask("Ma GD: FT24350123456 ND chuyen tien MBVCB.7788990011.abc").text
        assertFalse(out.contains("FT24350123456"))
        assertFalse(out.contains("7788990011"))
        assertTrue(out.contains("chuyen tien"))
    }

    @Test fun `masks phone email and id number`() {
        val out = PiiMasker.mask("Lien he 0912 345 678 hoac a.b@gmail.com, CCCD 001099012345").text
        assertFalse(out.contains("345 678"))
        assertFalse(out.contains("gmail"))
        assertFalse(out.contains("001099012345"))
        assertTrue(out.contains("[PHONE]"))
        assertTrue(out.contains("[EMAIL]"))
    }

    @Test fun `person names become tokens that restore locally`() {
        val masked = PiiMasker.mask("cho anh Toàn mượn 500k, NGUYEN VAN A chuyen tien", listOf("Toàn", "Nguyen Van A"))
        assertFalse(masked.text.contains("Toàn"))
        assertFalse(masked.text.contains("NGUYEN VAN A"))
        assertTrue(masked.text.contains("500k"))
        assertEquals("Toàn", masked.restore("[PERSON_2]"))
        assertEquals("Nguyen Van A trả", masked.restore("[PERSON_1] trả"))
    }

    @Test fun `name inside another word is not masked`() {
        val untouched = PiiMasker.mask("Toanh dep", listOf("Toàn"))
        assertEquals("Toanh dep", untouched.text)
    }
}
