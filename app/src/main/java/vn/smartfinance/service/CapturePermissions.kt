package vn.smartfinance.service

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat

/** Trạng thái và lối tắt cài đặt hệ thống cho màn Hướng dẫn cấp quyền. */
object CapturePermissions {

    /**
     * Android 8.1+ hỏi thẳng NotificationManager: ngay lúc vừa bật lại quyền, Settings.Secure có thể chưa cập nhật nên
     * cách đọc cũ còn báo "không có quyền" (cảnh báo D106 không tự gỡ).
     */
    fun hasNotificationAccess(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            context.getSystemService(NotificationManager::class.java)
                ?.isNotificationListenerAccessGranted(ComponentName(context, BankNotificationListenerService::class.java)) == true
        } else {
            context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)
        }

    fun isBatteryUnrestricted(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true

    /** Android 11+ mở thẳng trang bật quyền của app; bản cũ hơn mở danh sách chung. */
    fun notificationAccessIntent(context: Context): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                ComponentName(context, BankNotificationListenerService::class.java).flattenToString(),
            )
        } else {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        }

    fun notificationAccessFallbackIntent(): Intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)

    /** Trang Thông tin ứng dụng: Pin → Không hạn chế; cũng là nơi "Cho phép cài đặt bị hạn chế". */
    fun appDetailsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))

    fun batteryOptimizationListIntent(): Intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
}
