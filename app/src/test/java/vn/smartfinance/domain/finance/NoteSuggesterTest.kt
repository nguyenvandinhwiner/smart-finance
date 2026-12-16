package vn.smartfinance.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Test
import vn.smartfinance.domain.model.Transaction

class NoteSuggesterTest {

    private val history = listOf(
        tx(t = 1, category = 1, note = "Cà phê"),
        tx(t = 2, category = 1, note = "cà phê "),
        tx(t = 3, category = 2, note = "Cà phê sáng"),
        tx(t = 4, category = 2, note = "Đổ xăng"),
        tx(t = 5, category = 2, note = "Đổ xăng"),
        tx(t = 6, category = 2, note = "Đổ xăng"),
        tx(t = 7, category = 1, note = null),
    )

    @Test
    fun `uu tien cung danh muc roi den tan suat`() {
        assertEquals(listOf("cà phê", "Đổ xăng", "Cà phê sáng"), NoteSuggester.suggest(history, categoryId = 1, query = ""))
        assertEquals(listOf("Đổ xăng", "Cà phê sáng", "cà phê"), NoteSuggester.suggest(history, categoryId = 2, query = ""))
    }

    @Test
    fun `loc theo tu dang go khong dau va bo goi y trung khop hoan toan`() {
        assertEquals(listOf("Cà phê sáng"), NoteSuggester.suggest(history, categoryId = 1, query = "ca phe"))
        assertEquals(listOf("Đổ xăng"), NoteSuggester.suggest(history, categoryId = null, query = "xang"))
    }

    @Test
    fun `gioi han so goi y`() {
        assertEquals(1, NoteSuggester.suggest(history, categoryId = null, query = "", limit = 1).size)
    }

    private fun tx(t: Long, category: Long, note: String?) =
        Transaction(profileId = 1, timestamp = t, amount = -1, walletId = 1, categoryId = category, note = note)
}
