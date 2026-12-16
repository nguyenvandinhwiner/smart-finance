package vn.smartfinance.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.smartfinance.domain.model.TransactionSource

class DedupCheckerTest {
    private val a = DedupKey(timestamp = 1_000, amount = -50_000, walletId = 1)
    private val b = DedupKey(timestamp = 2_000, amount = -20_000, walletId = 1)

    @Test
    fun `nhap lai cung tep khong them dong nao`() {
        assertEquals(emptyList<Int>(), DedupChecker.filterNew(listOf(a, b), listOf(a, b)))
    }

    @Test
    fun `giu du giao dich giong het nhau co that trong tep`() {
        assertEquals(listOf(0, 1), DedupChecker.filterNew(emptyList(), listOf(a, a)))
        // DB đã có 1 bản ⇒ chỉ thêm bản thứ hai
        assertEquals(listOf(1), DedupChecker.filterNew(listOf(a), listOf(a, a)))
    }

    @Test
    fun `chi them dong moi khi tep co them du lieu`() {
        assertEquals(listOf(1), DedupChecker.filterNew(listOf(a), listOf(a, b)))
    }

    @Test
    fun `trung gan dung trong cua so 2 phut cho nguon tu dong`() {
        assertTrue(DedupChecker.isNearDuplicate(a.copy(timestamp = a.timestamp + 299_000), listOf(a)))
        assertFalse(DedupChecker.isNearDuplicate(a.copy(timestamp = a.timestamp + 301_000), listOf(a)))
        assertFalse(DedupChecker.isNearDuplicate(a.copy(walletId = 2), listOf(a)))
    }

    @Test
    fun `hash on dinh va phan biet nguon, ho so, lan xuat hien`() {
        val h = DedupChecker.hash(1, a, TransactionSource.IMPORT)
        assertEquals(h, DedupChecker.hash(1, a, TransactionSource.IMPORT))
        assertEquals(64, h.length)
        assertNotEquals(h, DedupChecker.hash(2, a, TransactionSource.IMPORT))
        assertNotEquals(h, DedupChecker.hash(1, a, TransactionSource.NOTIFICATION))
        assertNotEquals(h, DedupChecker.hash(1, a, TransactionSource.IMPORT, occurrence = 1))
    }
}
