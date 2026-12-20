package vn.smartfinance.ui.feature.quickaction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.smartfinance.service.ReceiptScanReport
import java.time.ZoneId
import java.time.ZonedDateTime

class QuickActionsTest {
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")

    @Test fun `swiping cycles through add, scan and voice in both directions`() {
        assertEquals(QuickAction.SCAN, QuickAction.ADD.step(forward = true))
        assertEquals(QuickAction.VOICE, QuickAction.SCAN.step(forward = true))
        assertEquals(QuickAction.ADD, QuickAction.VOICE.step(forward = true))
        assertEquals(QuickAction.VOICE, QuickAction.ADD.step(forward = false))
        assertEquals(QuickAction.ADD, QuickAction.SCAN.step(forward = false))
    }

    @Test fun `today starts at local midnight and week covers 7 days including today`() {
        val now = ZonedDateTime.of(2026, 12, 20, 23, 50, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(ZonedDateTime.of(2026, 12, 20, 0, 0, 0, 0, zone).toInstant().toEpochMilli(), ScanRange.TODAY.startMillis(now, zone))
        assertEquals(ZonedDateTime.of(2026, 12, 14, 0, 0, 0, 0, zone).toInstant().toEpochMilli(), ScanRange.WEEK.startMillis(now, zone))
    }

    @Test fun `result lists duplicates and limited photo access`() {
        val lines = resultLines(ScanRange.TODAY, ReceiptScanReport(images = 4, saved = 1, duplicates = 2, notReceipts = 1, limitedAccess = true))
        assertTrue(lines.any { it.contains("2 khoản đã có") })
        assertTrue(lines.any { it.contains("Cho phép tất cả") })
        assertTrue(resultLines(ScanRange.WEEK, ReceiptScanReport()).single().contains("Không thấy ảnh"))
    }
}
