package vn.smartfinance.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class NotificationSegmentsTest {
    private val m1 = NotificationSegment("TK x123 -50,000VND luc 10:01 SD 1,000,000", 1_000)
    private val m2 = NotificationSegment("TK x123 -50,000VND luc 10:02 SD 950,000", 2_000)

    @Test fun `thong bao SMS gop 2 tin tach thanh 2 doan`() {
        val got = NotificationSegments.merge(listOf(m1, m2), emptyList(), bigText = null, text = m2.text)
        assertEquals(listOf(m1, m2), got)
    }

    @Test fun `thong bao InboxStyle lay tung dong`() {
        val got = NotificationSegments.merge(emptyList(), listOf("dong 1", "dong 2"), bigText = null, text = "2 thong bao moi")
        assertEquals(listOf("dong 1", "dong 2"), got.map { it.text })
    }

    @Test fun `thong bao don le dung van ban dai roi van ban ngan`() {
        assertEquals("dai", NotificationSegments.merge(emptyList(), emptyList(), "dai", "ngan").single().text)
        assertEquals("ngan", NotificationSegments.merge(emptyList(), emptyList(), " ", "ngan").single().text)
        assertEquals(emptyList<NotificationSegment>(), NotificationSegments.merge(emptyList(), emptyList(), null, null))
    }

    @Test fun `van tay on dinh khi thong bao gop them tin va doi tieu de`() {
        assertEquals(
            NotificationSegments.fingerprint("pkg", "MBBank", m1),
            NotificationSegments.fingerprint("pkg", "2 tin nhan moi", m1),
        )
        assertNotEquals(NotificationSegments.fingerprint("pkg", "MBBank", m1), NotificationSegments.fingerprint("pkg", "MBBank", m2))
        val single = NotificationSegment("Ban vua nhan tien", null, standalone = true)
        assertNotEquals(
            NotificationSegments.fingerprint("pkg", "+50,000", single),
            NotificationSegments.fingerprint("pkg", "+70,000", single),
        )
    }
}
