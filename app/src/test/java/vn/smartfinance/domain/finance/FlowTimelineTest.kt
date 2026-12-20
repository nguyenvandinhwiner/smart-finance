package vn.smartfinance.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Test
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.Transaction
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

class FlowTimelineTest {

    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private val categories = listOf(
        Category(id = 1, profileId = 1, name = "Ăn Uống", kind = CategoryKind.EXPENSE, color = "", icon = ""),
        Category(id = 2, profileId = 1, name = "Lương", kind = CategoryKind.INCOME, color = "", icon = ""),
        Category(id = 3, profileId = 1, name = "Cho vay", kind = CategoryKind.LEND, color = "", icon = ""),
    )
    private val txs = listOf(
        tx(1, "2026-12-01T08:00", -50_000, 1),
        tx(2, "2026-12-08T12:00", 20_000_000, 2),
        tx(3, "2026-12-31T23:30", -300_000, 1),
        tx(4, "2026-12-15T10:00", -1_000_000, 3),
        tx(5, "2026-12-16T10:00", -999_000, 1, excluded = true),
        tx(6, "2026-01-05T10:00", -70_000, 1),
        tx(7, "2025-12-31T10:00", -10_000, 1),
    )
    private val december = YearMonth.of(2026, 12)

    @Test
    fun `theo ngay co du moi ngay trong thang va bo khoan no, khoan khong dua vao bao cao`() {
        val points = FlowTimeline.build(txs, categories, december, TimelineScale.DAY, zone)
        assertEquals(31, points.size)
        assertEquals(50_000L, points[0].expense)
        assertEquals(20_000_000L, points[7].income)
        assertEquals(0L, points[14].expense)
        assertEquals(0L, points[15].expense)
        assertEquals(300_000L, points[30].expense)
        assertEquals("Ngày 31/12", points[30].title)
    }

    @Test
    fun `theo tuan chia 1-7 den 29-cuoi thang`() {
        val points = FlowTimeline.build(txs, categories, december, TimelineScale.WEEK, zone)
        assertEquals(listOf("1–7", "8–14", "15–21", "22–28", "29–31"), points.map { it.label })
        assertEquals(listOf(50_000L, 0L, 0L, 0L, 300_000L), points.map { it.expense })
        assertEquals(20_000_000L, points[1].income)
    }

    @Test
    fun `theo thang lay 12 thang ket thuc o thang dang xem`() {
        val points = FlowTimeline.build(txs, categories, december, TimelineScale.MONTH, zone)
        assertEquals(12, points.size)
        assertEquals("T1", points.first().label)
        assertEquals("Tháng 12/2026", points.last().title)
        assertEquals(70_000L, points.first().expense)
        assertEquals(350_000L, points.last().expense)
        val crossYear = FlowTimeline.build(txs, categories, YearMonth.of(2026, 3), TimelineScale.MONTH, zone)
        assertEquals("Tháng 4/2025", crossYear.first().title)
        assertEquals(10_000L, crossYear[8].expense)
    }

    private fun tx(id: Long, iso: String, amount: Long, category: Long, excluded: Boolean = false) = Transaction(
        id = id, profileId = 1, timestamp = LocalDateTime.parse(iso).atZone(zone).toInstant().toEpochMilli(),
        amount = amount, walletId = 10, categoryId = category, excludeFromReport = excluded,
    )

    @Test
    fun `ty le tiet kiem tung moc va ca ky`() {
        val points = listOf(
            FlowPoint("1", "a", income = 10_000_000, expense = 7_500_000),
            FlowPoint("2", "b", income = 0, expense = 200_000),
            FlowPoint("3", "c", income = 1_000_000, expense = 1_500_000),
        )
        org.junit.Assert.assertEquals(25.0, points[0].savingRate!!, 0.001)
        org.junit.Assert.assertNull(points[1].savingRate)
        org.junit.Assert.assertEquals(-50.0, points[2].savingRate!!, 0.001)
        org.junit.Assert.assertEquals(16.364, FlowTimeline.savingRate(points)!!, 0.001) // (11tr − 9,2tr) / 11tr
    }
}
