package vn.smartfinance.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import vn.smartfinance.R
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.model.Transaction
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Thông báo tổng hợp giao dịch chờ ghi chú; bấm vào mở màn Duyệt & Bổ sung ghi chú. */
object CaptureNotifications {
    const val EXTRA_OPEN = "vn.smartfinance.extra.OPEN"
    const val OPEN_REVIEW = "review"
    private const val CHANNEL_ID = "pending_notes"
    private const val NOTIFICATION_ID = 2130
    private const val MAX_LINES = 5
    private val TIME = DateTimeFormatter.ofPattern("HH:mm dd/MM")

    fun canPost(context: Context): Boolean {
        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return granted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun showPendingSummary(context: Context, pending: List<Transaction>) {
        if (pending.isEmpty() || !canPost(context)) return
        ensureChannel(context)
        val title = "${pending.size} giao dịch chờ bổ sung ghi chú"
        val style = NotificationCompat.InboxStyle().setSummaryText("Bấm để duyệt nhanh")
        pending.take(MAX_LINES).forEach { style.addLine(line(it)) }
        val publicVersion = base(context, title).setContentText("Mở Smart Finance để duyệt").build()
        val notification = base(context, title)
            .setContentText("Bấm để duyệt và ghi chú từng giao dịch")
            .setStyle(style)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .build()
        // canPost() đã kiểm tra quyền POST_NOTIFICATIONS ngay trên.
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }

    private fun base(context: Context, title: String) = NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_stat_pending)
        .setContentTitle(title)
        .setContentIntent(openReviewIntent(context))
        .setAutoCancel(true)
        .setCategory(NotificationCompat.CATEGORY_REMINDER)

    private fun line(tx: Transaction): String {
        val time = Instant.ofEpochMilli(tx.timestamp).atZone(ZoneId.systemDefault()).format(TIME)
        return "${Money.format(tx.amount, signed = true)} · $time"
    }

    private fun openReviewIntent(context: Context): PendingIntent? {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
            putExtra(EXTRA_OPEN, OPEN_REVIEW)
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        } ?: return null
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun ensureChannel(context: Context) {
        val channel = NotificationChannel(CHANNEL_ID, "Nhắc ghi chú giao dịch", NotificationManager.IMPORTANCE_DEFAULT)
            .apply { description = "Tổng hợp giao dịch tự động cần bổ sung ghi chú (mặc định 21:30)" }
        context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
    }
}
