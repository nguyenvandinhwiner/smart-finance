package vn.smartfinance.service

import java.time.Duration
import java.time.ZonedDateTime

/** Tính thời gian chờ tới lần nhắc kế tiếp (mặc định 21:30) — Kotlin thuần để test được. */
object ReminderSchedule {
    fun delayUntilNext(now: ZonedDateTime, hour: Int, minute: Int): Duration {
        val today = now.withHour(hour).withMinute(minute).withSecond(0).withNano(0)
        val next = if (today.isAfter(now)) today else today.plusDays(1)
        return Duration.between(now, next)
    }
}
