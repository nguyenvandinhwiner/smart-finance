package vn.smartfinance.ui.feature.debt

import org.junit.Assert.assertEquals
import org.junit.Test
import vn.smartfinance.domain.finance.DebtEntry
import vn.smartfinance.domain.finance.DebtLoan
import vn.smartfinance.domain.finance.PersonDebt
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.Transaction

class DebtBookSearchTest {

    private fun person(name: String, outstanding: Long): PersonDebt {
        val tx = Transaction(profileId = 1, timestamp = 1, amount = -outstanding, walletId = 1, categoryId = 1, personName = name)
        return PersonDebt(name.lowercase(), name, listOf(DebtLoan("1", listOf(DebtEntry(tx, CategoryKind.LEND, outstanding)))))
    }

    private val state = DebtBookUiState(
        people = listOf(person("Phòng Kỹ thuật", 100), person("A Toàn", 50), person("Đức", 0)),
    )

    @Test fun `tim khong dau, khong phan biet hoa thuong`() {
        assertEquals(listOf("Phòng Kỹ thuật"), state.matching(" PHONG ").map { it.displayName })
        assertEquals(listOf("A Toàn"), state.matching("toan").map { it.displayName })
    }

    @Test fun `o tim trong giu nguyen danh sach va nguoi da tat toan chi hien khi bat loc`() {
        assertEquals(2, state.matching("").size)
        assertEquals(emptyList<String>(), state.matching("duc").map { it.displayName })
        assertEquals(listOf("Đức"), state.copy(showSettled = true).matching("duc").map { it.displayName })
    }
}
