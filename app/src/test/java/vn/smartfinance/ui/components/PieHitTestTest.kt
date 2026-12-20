package vn.smartfinance.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PieHitTestTest {
    private val percents = listOf(50.0, 25.0, 25.0) // 12h→6h, 6h→9h, 9h→12h theo chiều kim đồng hồ

    private fun hit(x: Float, y: Float, inner: Float = 0.5f) = PieHitTest.sliceAt(x, y, 100f, 100f, percents, inner)

    @Test fun `lat theo goc bat dau tu 12 gio chieu kim dong ho`() {
        assertEquals(0, hit(90f, 50f)) // 3 giờ
        assertEquals(0, hit(55f, 5f)) // ngay sau 12 giờ
        assertEquals(1, hit(30f, 90f)) // giữa 6h và 9h
        assertEquals(2, hit(10f, 45f)) // ngay sau 9 giờ
        assertEquals(2, hit(45f, 5f)) // ngay trước 12 giờ
    }

    @Test fun `ngoai vong hoac trong lo giua thi khong trung`() {
        assertNull(hit(50f, 50f))
        assertNull(hit(60f, 50f))
        assertNull(hit(2f, 2f))
        assertEquals(0, hit(60f, 50f, inner = 0f))
        assertNull(PieHitTest.sliceAt(10f, 10f, 100f, 100f, emptyList(), 0f))
    }

    @Test fun `ti le khong du 100 van chia theo ti trong`() {
        assertEquals(1, PieHitTest.sliceAt(10f, 50f, 100f, 100f, listOf(1.0, 1.0), 0f)) // 9 giờ = nửa sau
    }
}
