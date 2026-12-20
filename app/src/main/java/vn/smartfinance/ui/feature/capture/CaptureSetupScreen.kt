package vn.smartfinance.ui.feature.capture

import android.app.TimePickerDialog
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.smartfinance.ui.components.BackTopBar

/** Thiết lập Quét tự động + Hướng dẫn cấp quyền (Truy cập thông báo, Pin không hạn chế…). */
@Composable
fun CaptureSetupScreen(onBack: () -> Unit, viewModel: CaptureSetupViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var refreshTick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        refreshTick++
        viewModel.onResume(PermissionStatus.read(context).notificationAccess)
    }
    val permissions = remember(refreshTick) { PermissionStatus.read(context) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(state.message) {
        state.message?.let { snackbar.showSnackbar(it); viewModel.consumeMessage() }
    }

    Scaffold(
        topBar = { BackTopBar("Quét tự động", "Cài Đặt", onBack) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            ToggleRow(
                title = "Bật Quét tự động",
                detail = "Tự ghi giao dịch từ thông báo ngân hàng/ví, SMS và ảnh chụp biên lai",
                checked = state.enabled,
                onChange = viewModel::setEnabled,
            )
            HorizontalDivider()
            Section("1. Cấp quyền")
            PermissionSection(permissions, state.settings.screenshotOcrEnabled, onChanged = {
                refreshTick++
                viewModel.onResume(PermissionStatus.read(context).notificationAccess)
            })
            HorizontalDivider()
            Section("Kiểm tra hoạt động")
            DiagnosticsSection(state.enabled, permissions.notificationAccess, state.diagnostics, onEnable = { viewModel.setEnabled(true) })
            HorizontalDivider()
            Section("2. Tuỳ chọn")
            ToggleRow(
                title = "Quét ảnh chụp màn hình biên lai (OCR)",
                detail = "Mỗi ngày quét 1 lần các ảnh chụp chuyển khoản mới bằng ML Kit, chạy trên máy",
                checked = state.settings.screenshotOcrEnabled,
                onChange = viewModel::setScreenshotOcr,
            )
            if (state.settings.screenshotOcrEnabled) {
                TimeRow(
                    title = "Giờ quét ảnh hằng ngày",
                    detail = "Nên đặt trước giờ nhắc để giao dịch quét được có trong thông báo tổng hợp",
                    hour = state.settings.screenshotScanHour,
                    minute = state.settings.screenshotScanMinute,
                    onPick = viewModel::setScreenshotScanTime,
                )
            }
            TimeRow(
                title = "Giờ nhắc bổ sung ghi chú",
                detail = "Mỗi ngày gửi 1 thông báo tổng hợp giao dịch chờ ghi chú",
                hour = state.settings.reminderHour,
                minute = state.settings.reminderMinute,
                onPick = viewModel::setReminderTime,
            )
            RemoteRulesField(state.settings.remoteRulesUrl.orEmpty(), state.syncing, viewModel::saveRemoteUrl)
            HorizontalDivider()
            Section("3. Đồng bộ Google Sheets")
            SheetSyncSection(onMessage = viewModel::showMessage)
            HorizontalDivider()
            Section("Ngân hàng & ví hỗ trợ (${state.banks.size})")
            Text(
                state.banks.joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            Text(
                "Thêm ngân hàng mới không cần cập nhật app: đặt URL tệp quy tắc JSON ở trên.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            )
        }
    }
}

@Composable
private fun RemoteRulesField(saved: String, syncing: Boolean, onSave: (String) -> Unit) {
    var url by rememberSaveable(saved) { mutableStateOf(saved) }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = url,
            onValueChange = { url = it },
            label = { Text("URL quy tắc ngân hàng (https://…)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            if (syncing) Text("Đang tải…", Modifier.padding(end = 12.dp))
            Button(onClick = { onSave(url) }, enabled = !syncing) { Text(if (url.isBlank()) "Lưu" else "Lưu & cập nhật") }
        }
    }
}

@Composable
private fun TimeRow(title: String, detail: String, hour: Int, minute: Int, onPick: (Int, Int) -> Unit) {
    val context = LocalContext.current
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(detail) },
        trailingContent = { Text("%02d:%02d".format(hour, minute), style = MaterialTheme.typography.titleMedium) },
        modifier = Modifier.clickable {
            TimePickerDialog(context, { _, h, m -> onPick(h, m) }, hour, minute, true).show()
        },
    )
}

@Composable
private fun ToggleRow(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(detail) },
        trailingContent = { Switch(checked = checked, onCheckedChange = onChange) },
        modifier = Modifier.clickable { onChange(!checked) },
    )
}

@Composable
private fun Section(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}
