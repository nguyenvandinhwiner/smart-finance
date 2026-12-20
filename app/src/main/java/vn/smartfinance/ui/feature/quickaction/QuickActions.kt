package vn.smartfinance.ui.feature.quickaction

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/** Ba thao tác của nút giữa thanh dưới, đổi bằng cách vuốt lên/xuống trên nút (D107). */
enum class QuickAction(val label: String) {
    ADD("Thêm giao dịch"),
    SCAN("Quét ảnh biên lai"),
    VOICE("Ghi âm giao dịch");

    /** Vuốt lên ([forward] = true) sang thao tác kế, vuốt xuống về thao tác trước; vòng tròn. */
    fun step(forward: Boolean): QuickAction = entries[(ordinal + if (forward) 1 else entries.size - 1) % entries.size]
}

/** Khoảng ảnh cần quét tay. */
enum class ScanRange(val label: String, private val days: Long) {
    TODAY("Hôm nay", 0),
    WEEK("7 ngày qua", 6);

    /** Đầu ngày (00:00 giờ máy) của ngày đầu khoảng. */
    fun startMillis(nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Long =
        ZonedDateTime.ofInstant(Instant.ofEpochMilli(nowMillis), zone).toLocalDate().minusDays(days)
            .atStartOfDay(zone).toInstant().toEpochMilli()
}
