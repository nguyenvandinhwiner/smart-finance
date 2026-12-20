package vn.smartfinance.service

import android.app.Notification
import android.os.Bundle
import vn.smartfinance.domain.finance.DedupChecker

/**
 * Một tin trong thông báo; [time] = giờ riêng của tin (MessagingStyle), null nếu không có.
 * [standalone] = thông báo chỉ có một văn bản (tiêu đề có thể mang số tiền nên được tính vào dấu vân tay).
 */
data class NotificationSegment(val text: String, val time: Long?, val standalone: Boolean = false)

/**
 * Tách thông báo thành từng tin. Khi có 2 biến động liên tiếp, app SMS (MessagingStyle) và nhiều app ngân hàng
 * (InboxStyle) CẬP NHẬT một thông báo chứa cả hai tin; chỉ đọc EXTRA_TEXT/BIG_TEXT sẽ bỏ sót một giao dịch.
 * Tin cũ được xử lý lại sẽ bị chặn bởi `dedupHash` theo nội dung (D104).
 */
object NotificationSegments {
    private const val MAX_SEGMENTS = 10
    private const val KEY_TEXT = "text"
    private const val KEY_TIME = "time"

    fun from(extras: Bundle): List<NotificationSegment> {
        @Suppress("DEPRECATION")
        val messages = extras.getParcelableArray(Notification.EXTRA_MESSAGES).orEmpty()
            .mapNotNull { it as? Bundle }
            .mapNotNull { b -> b.getCharSequence(KEY_TEXT)?.toString()?.let { NotificationSegment(it, b.getLong(KEY_TIME).takeIf { t -> t > 0 }) } }
        val lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES).orEmpty().map(CharSequence::toString)
        return merge(
            messages = messages,
            lines = lines,
            bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString(),
            text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
        )
    }

    /** Ưu tiên danh sách tin (Messaging) → các dòng (Inbox) → văn bản dài → văn bản ngắn; bỏ trùng, giữ tối đa 10 tin mới nhất. */
    fun merge(messages: List<NotificationSegment>, lines: List<String>, bigText: String?, text: String?): List<NotificationSegment> {
        val all = when {
            messages.isNotEmpty() -> messages
            lines.isNotEmpty() -> lines.map { NotificationSegment(it, null) }
            else -> listOfNotNull(bigText?.takeIf(String::isNotBlank) ?: text).map { NotificationSegment(it, null, standalone = true) }
        }
        return all.filter { it.text.isNotBlank() }.distinctBy { it.text to it.time }.takeLast(MAX_SEGMENTS)
    }

    /**
     * Dấu vân tay nội dung (băm ngay, không giữ văn bản gốc). Tin trong danh sách bỏ qua tiêu đề vì tiêu đề
     * thay đổi khi thông báo gộp thêm tin ("2 tin nhắn mới").
     */
    fun fingerprint(packageName: String, title: String, segment: NotificationSegment): String {
        val head = if (segment.standalone) title.trim() else ""
        return DedupChecker.sha256("$packageName|$head|${segment.text.trim()}|${segment.time ?: ""}")
    }
}
