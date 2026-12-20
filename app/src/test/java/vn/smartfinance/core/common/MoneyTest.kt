package vn.smartfinance.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyTest {

    @Test
    fun `dinh dang co phan cach hang nghin va dau`() {
        assertEquals("1.234.567 ₫", Money.format(1_234_567))
        assertEquals("−50.000 ₫", Money.format(-50_000))
        assertEquals("+50.000 ₫", Money.format(50_000, signed = true))
        assertEquals("0 ₫", Money.format(0, signed = true))
        assertEquals("999 ₫", Money.format(999))
    }

    @Test
    fun `dang gon cho the nho`() {
        assertEquals("1,25tr", Money.compact(1_250_000))
        assertEquals("45k", Money.compact(45_000))
        assertEquals("−2 tỷ", Money.compact(-2_000_000_000))
        assertEquals("500", Money.compact(500))
    }

    @Test
    fun `doc so tien nguoi dung go`() {
        assertEquals(120_000L, Money.parse("120000"))
        assertEquals(120_000L, Money.parse("120.000"))
        assertEquals(1_200_000L, Money.parse("1,200,000"))
        assertEquals(50_000L, Money.parse("50k"))
        assertEquals(1_500_000L, Money.parse("1,5tr"))
        assertEquals(1_500_000L, Money.parse("1.5 triệu"))
        assertEquals(2_000_000_000L, Money.parse("2 tỷ"))
        assertEquals(1_250L, Money.parse("1.25k"))
    }

    @Test
    fun `tu choi dau vao khong hop le`() {
        assertNull(Money.parse(""))
        assertNull(Money.parse("abc"))
        assertNull(Money.parse("0"))
        assertNull(Money.parse("12.34"))
        assertNull(Money.parse("-500"))
        assertNull("Vượt trần 1 nghìn tỷ", Money.parse("2000000000000"))
        assertNull(Money.parse("999999999 tỷ"))
    }

    @Test
    fun `phan tram dung dau phay khong phu thuoc locale`() {
        assertEquals("57,5%", Money.percent(57.4999))
        assertEquals("0,0%", Money.percent(0.0))
        assertEquals("-12,3%", Money.percent(-12.34))
    }

    @Test
    fun `doc so du co dau va so 0`() {
        assertEquals(0L, Money.parseSigned("0"))
        assertEquals(-500_000L, Money.parseSigned("-500k"))
        assertEquals(-1_200_000L, Money.parseSigned("−1,2tr"))
        assertEquals(2_000_000L, Money.parseSigned("2.000.000"))
        assertEquals(null, Money.parseSigned("-"))
        assertEquals(null, Money.parseSigned("abc"))
    }

    @Test
    fun quickAmountsSuggestThousandsToMillions() {
        assertEquals(listOf(5_000L, 50_000L, 500_000L, 5_000_000L), Money.quickAmounts("5"))
        assertEquals(listOf(15_000L, 150_000L, 1_500_000L, 15_000_000L), Money.quickAmounts(" 15 "))
        assertEquals(listOf(1_500_000L, 15_000_000L, 150_000_000L, 1_500_000_000L), Money.quickAmounts("1500"))
        assertEquals(emptyList<Long>(), Money.quickAmounts("50k"))
        assertEquals(emptyList<Long>(), Money.quickAmounts("1,5"))
        assertEquals(emptyList<Long>(), Money.quickAmounts("12000"))
        assertEquals(emptyList<Long>(), Money.quickAmounts("0"))
        assertEquals(emptyList<Long>(), Money.quickAmounts(""))
    }
}
