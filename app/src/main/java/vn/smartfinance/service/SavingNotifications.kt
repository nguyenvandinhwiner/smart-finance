package vn.smartfinance.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import vn.smartfinance.R

/** Báo sổ tiết kiệm đáo hạn; bấm mở app (thẻ nhắc ở Tổng quan dẫn tới màn Tiết Kiệm để tất toán/gửi tiếp). */
object SavingNotifications {
    private const val CHANNEL_ID = "saving_maturity"
    private const val NOTIFICATION_ID = 2140

    /** Chỉ hiện tên sổ, không hiện số tiền (thông báo có thể lộ trên màn khoá). */
    fun showMatured(context: Context, names: List<String>) {
        if (names.isEmpty() || !CaptureNotifications.canPost(context)) return
        ensureChannel(context)
        val title = if (names.size == 1) "Sổ \"${names.first()}\" đã đáo hạn" else "${names.size} sổ tiết kiệm đã đáo hạn"
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_pending)
            .setContentTitle(title)
            .setContentText("Mở app để tất toán hoặc cập nhật lãi suất, kỳ hạn gửi mới")
            .setContentIntent(openApp(context))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .build()
        // canPost() đã kiểm tra quyền POST_NOTIFICATIONS ngay trên.
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }

    private fun openApp(context: Context): PendingIntent? {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP) ?: return null
        return PendingIntent.getActivity(context, 1, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun ensureChannel(context: Context) {
        val channel = NotificationChannel(CHANNEL_ID, "Sổ tiết kiệm đáo hạn", NotificationManager.IMPORTANCE_DEFAULT)
            .apply { description = "Nhắc tất toán hoặc gửi tiếp khi sổ tiết kiệm tới ngày đáo hạn" }
        context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
    }
}
