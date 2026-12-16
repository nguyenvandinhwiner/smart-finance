package vn.smartfinance.ui.feature.capture

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import vn.smartfinance.data.ocr.ScreenshotReceiptScanner
import vn.smartfinance.service.CaptureNotifications
import vn.smartfinance.service.CapturePermissions
import vn.smartfinance.ui.theme.IncomeColor

/** Trạng thái quyền đọc lại mỗi lần màn hình quay lại (ON_RESUME). */
data class PermissionStatus(
    val notificationAccess: Boolean,
    val postNotifications: Boolean,
    val batteryUnrestricted: Boolean,
    val images: Boolean,
) {
    companion object {
        fun read(context: Context) = PermissionStatus(
            notificationAccess = CapturePermissions.hasNotificationAccess(context),
            postNotifications = CaptureNotifications.canPost(context),
            batteryUnrestricted = CapturePermissions.isBatteryUnrestricted(context),
            images = ScreenshotReceiptScanner.hasImagePermission(context),
        )
    }
}

/** Hướng dẫn cấp 4 quyền: truy cập thông báo, gửi thông báo, pin không hạn chế, đọc ảnh (cho OCR). */
@Composable
fun PermissionSection(status: PermissionStatus, ocrEnabled: Boolean, onChanged: () -> Unit) {
    val context = LocalContext.current
    val notifyLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onChanged() }
    val imageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { onChanged() }

    PermissionRow(
        title = "Truy cập thông báo",
        detail = "Để đọc thông báo biến động số dư của app ngân hàng/ví và SMS. Bật \"Smart Finance\" trong danh sách.",
        granted = status.notificationAccess,
    ) { context.open(CapturePermissions.notificationAccessIntent(context), CapturePermissions.notificationAccessFallbackIntent()) }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        PermissionRow(
            title = "Gửi thông báo nhắc",
            detail = "Để nhắc bạn bổ sung ghi chú cho giao dịch mỗi tối.",
            granted = status.postNotifications,
        ) { notifyLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
    }
    PermissionRow(
        title = "Pin: Không hạn chế",
        detail = "Mở Thông tin ứng dụng → Pin (Mức sử dụng pin) → chọn \"Không hạn chế\" để hệ thống không tắt trình đọc thông báo.",
        granted = status.batteryUnrestricted,
    ) { context.open(CapturePermissions.appDetailsIntent(context), CapturePermissions.batteryOptimizationListIntent()) }
    if (ocrEnabled) {
        PermissionRow(
            title = "Đọc ảnh chụp màn hình",
            detail = "Để nhận diện biên lai chuyển khoản bằng OCR ngay trên máy (ảnh không rời thiết bị).",
            granted = status.images,
        ) { imageLauncher.launch(ScreenshotReceiptScanner.imagePermissions().toTypedArray()) }
    }
    TipsCard()
}

@Composable
private fun PermissionRow(title: String, detail: String, granted: Boolean, onGrant: () -> Unit) {
    ListItem(
        headlineContent = { Text(if (granted) "✅ $title" else "⚠️ $title") },
        supportingContent = { Text(detail) },
        trailingContent = {
            if (granted) Text("Đã cấp", color = IncomeColor) else OutlinedButton(onClick = onGrant) { Text("Cấp quyền") }
        },
    )
}

@Composable
private fun TipsCard() {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.15f)),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Mẹo nếu không bật được", style = MaterialTheme.typography.titleSmall)
            Text(
                "• Android 13+ cài app từ tệp APK: nếu thấy \"Cài đặt bị hạn chế\", mở Thông tin ứng dụng → menu ⋮ → " +
                    "\"Cho phép cài đặt bị hạn chế\", rồi bật lại Truy cập thông báo.",
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                "• Xiaomi/OPPO/vivo/Samsung: bật thêm \"Tự khởi động\" và khoá app trong đa nhiệm để không bị dọn khi chạy ngầm.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

/** Mở màn cài đặt hệ thống; máy không hỗ trợ intent chính thì thử intent dự phòng, không crash. */
private fun Context.open(primary: Intent, fallback: Intent) {
    runCatching { startActivity(primary) }.onFailure { runCatching { startActivity(fallback) } }
}
