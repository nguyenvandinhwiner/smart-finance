package vn.smartfinance.service

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.ZoneId
import java.time.ZonedDateTime

class ReminderScheduleTest {
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private fun at(h: Int, m: Int, s: Int = 0) = ZonedDateTime.of(2026, 12, 17, h, m, s, 0, zone)

    @Test fun `before reminder time waits until today 21h30`() {
        assertEquals(Duration.ofMinutes(90), ReminderSchedule.delayUntilNext(at(20, 0), 21, 30))
    }

    @Test fun `at or after reminder time waits until tomorrow`() {
        assertEquals(Duration.ofHours(24), ReminderSchedule.delayUntilNext(at(21, 30), 21, 30))
        assertEquals(Duration.ofMinutes(23 * 60 + 30), ReminderSchedule.delayUntilNext(at(22, 0), 21, 30))
    }

    @Test fun `custom time is respected`() {
        assertEquals(Duration.ofSeconds(59), ReminderSchedule.delayUntilNext(at(6, 59, 1), 7, 0))
    }
}
