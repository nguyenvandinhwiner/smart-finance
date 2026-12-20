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

    @Test
    fun `giao dich vua ghi tu cung noi phat khong che giao dich moi cung so tien`() {
        val next = a.copy(timestamp = a.timestamp + 60_000)
        assertFalse(DedupChecker.isNearDuplicate(next, existing = listOf(a), sameOrigin = listOf(a)))
        // DB có 2 khoản khớp, chỉ 1 khoản đến từ cùng nơi phát ⇒ khoản còn lại (SMS/OCR) che bản này
        assertTrue(DedupChecker.isNearDuplicate(next, existing = listOf(a, a.copy(timestamp = a.timestamp + 1)), sameOrigin = listOf(a)))
    }

    @Test
    fun `contentHash on dinh theo noi dung va ho so`() {
        val h = DedupChecker.contentHash(1, TransactionSource.NOTIFICATION, "fp")
        assertEquals(h, DedupChecker.contentHash(1, TransactionSource.NOTIFICATION, "fp"))
        assertNotEquals(h, DedupChecker.contentHash(2, TransactionSource.NOTIFICATION, "fp"))
        assertNotEquals(h, DedupChecker.contentHash(1, TransactionSource.NOTIFICATION, "fp2"))
    }

    @Test fun `receipt check ignores wallet within the wider OCR window`() {
        val notification = DedupKey(timestamp = 0, amount = -75_000, walletId = 12)
        val receipt = DedupKey(timestamp = 14 * 60_000L, amount = -75_000, walletId = 11)
        assertFalse(DedupChecker.isNearDuplicate(receipt, listOf(notification)))
        assertTrue(DedupChecker.isNearDuplicate(receipt, listOf(notification), anyWallet = true, window = DedupChecker.OCR_WINDOW_MILLIS))
        assertFalse(DedupChecker.isNearDuplicate(receipt.copy(timestamp = 16 * 60_000L), listOf(notification), anyWallet = true, window = DedupChecker.OCR_WINDOW_MILLIS))
    }
}
