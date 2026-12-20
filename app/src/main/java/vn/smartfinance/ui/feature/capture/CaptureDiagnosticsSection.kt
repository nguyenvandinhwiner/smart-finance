package vn.smartfinance.ui.feature.capture

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import vn.smartfinance.service.CaptureDiagnosticsState
import vn.smartfinance.service.CaptureEvent
import vn.smartfinance.ui.components.appZone
import java.time.Instant
import java.time.format.DateTimeFormatter

/**
 * Cho người dùng tự thấy vì sao chưa ghi được giao dịch: công tắc, trình đọc thông báo, và kết quả các thông báo
 * ngân hàng/ví gần nhất (không hiện nội dung hay số tiền).
 */
@Composable
fun DiagnosticsSection(enabled: Boolean, notificationAccess: Boolean, diagnostics: CaptureDiagnosticsState, onEnable: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (!enabled) {
            Text("✗ Công tắc Quét tự động đang TẮT — thông báo ngân hàng sẽ bị bỏ qua.", color = MaterialTheme.colorScheme.error)
            TextButton(onClick = onEnable) { Text("Bật ngay") }
        } else {
            Status(true, "Quét tự động đang bật")
        }
        when {
            !notificationAccess -> Status(false, "Chưa có quyền Truy cập thông báo")
            diagnostics.listenerConnected -> Status(true, "Trình đọc thông báo đang chạy")
            else -> Status(
                false,
                "Trình đọc thông báo chưa chạy. Hãy tắt rồi bật lại quyền Truy cập thông báo, cho app Tự khởi động " +
                    "(Xiaomi/Oppo/Vivo) và đặt Pin = Không hạn chế.",
            )
        }
        Text("Thông báo ngân hàng/ví gần đây", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
        if (diagnostics.events.isEmpty()) {
            Text(
                "Chưa nhận thông báo nào kể từ khi mở app. Chuyển thử một khoản nhỏ rồi quay lại đây.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        diagnostics.events.forEach { EventRow(context, it) }
    }
}

@Composable
private fun Status(ok: Boolean, text: String) {
    Text(
        (if (ok) "✓ " else "✗ ") + text,
        style = MaterialTheme.typography.bodyMedium,
        color = if (ok) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
    )
}

@Composable
private fun EventRow(context: Context, event: CaptureEvent) {
    Text(
        "${TIME.format(Instant.ofEpochMilli(event.at).atZone(appZone))} · ${appLabel(context, event.packageName)} · ${event.kind.label}",
        style = MaterialTheme.typography.bodySmall,
    )
}

/** Tên app (nếu hệ thống cho xem), không thì tên gói — người dùng gửi tên gói để bổ sung mẫu ngân hàng. */
private fun appLabel(context: Context, packageName: String): String = runCatching {
    val pm = context.packageManager
    pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
}.getOrNull()?.takeIf { it.isNotBlank() && it != packageName }?.let { "$it ($packageName)" } ?: packageName

private val TIME = DateTimeFormatter.ofPattern("HH:mm dd/MM")
