package vn.smartfinance.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import vn.smartfinance.R

/**
 * Cảnh báo mất quyền Truy cập thông báo: thông báo ưu tiên cao + chấm/số trên icon app (kênh bật showBadge).
 * Bấm vào mở thẳng trang bật quyền. Không chứa dữ liệu tài chính nào.
 */
object AccessLossNotifications {
    private const val CHANNEL_ID = "capture_access_lost"
    private const val NOTIFICATION_ID = 2131

    /** false nếu người dùng chặn thông báo của app — khi đó chưa đánh dấu "đã cảnh báo" để lần sau thử lại. */
    fun show(context: Context, problem: AccessProblem): Boolean {
        if (!CaptureNotifications.canPost(context)) return false
        ensureChannel(context)
        val stopped = problem == AccessProblem.LISTENER_STOPPED
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_pending)
            .setContentTitle(if (stopped) "Smart Finance đã ngừng đọc thông báo" else "Smart Finance mất quyền đọc thông báo")
            .setContentText("Giao dịch ngân hàng sẽ KHÔNG được ghi tự động. Bấm để bật lại.")
            .setStyle(NotificationCompat.BigTextStyle().bigText(detail(stopped)))
            .setContentIntent(settingsIntent(context))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ERROR)
            .setNumber(1)
            .setBadgeIconType(NotificationCompat.BADGE_ICON_SMALL)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .build()
        // canPost() đã kiểm tra quyền POST_NOTIFICATIONS ngay trên.
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        return true
    }

    private fun detail(stopped: Boolean): String = if (stopped) {
        "Hệ thống đã tắt trình đọc thông báo (quyền vẫn còn) nên giao dịch ngân hàng sẽ KHÔNG được ghi tự động. " +
            "Bấm để TẮT rồi BẬT lại Smart Finance trong Truy cập thông báo; đặt Pin = Không hạn chế và bật Tự khởi động."
    } else {
        "Giao dịch ngân hàng sẽ KHÔNG được ghi tự động. Bấm để bật lại quyền Truy cập thông báo, " +
            "rồi đặt Pin = Không hạn chế để hệ thống không tự tắt."
    }

    fun cancel(context: Context) = NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)

    /** Trang bật quyền của riêng app (Android 11+); máy không có trang đó thì mở danh sách chung. */
    private fun settingsIntent(context: Context): PendingIntent {
        val direct = CapturePermissions.notificationAccessIntent(context)
        val intent = if (direct.resolveActivity(context.packageManager) != null) direct else CapturePermissions.notificationAccessFallbackIntent()
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return PendingIntent.getActivity(context, NOTIFICATION_ID, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun ensureChannel(context: Context) {
        val channel = NotificationChannel(CHANNEL_ID, "Cảnh báo mất quyền đọc thông báo", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Báo khi quyền Truy cập thông báo bị tắt hoặc trình đọc bị hệ thống dừng khiến Quét tự động ngừng hoạt động"
            setShowBadge(true)
        }
        context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
    }
}
