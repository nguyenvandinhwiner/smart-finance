package vn.smartfinance.ui.feature.capture

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.smartfinance.core.common.Money
import vn.smartfinance.data.local.entity.SheetSyncStatus

/** Webhook Apps Script + 5 giao dịch gần nhất kèm trạng thái đồng bộ. */
@Composable
fun SheetSyncSection(onMessage: (String) -> Unit, viewModel: SheetSyncViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.message) { state.message?.let { onMessage(it); viewModel.consumeMessage() } }
    if (!state.loaded) return
    var url by rememberSaveable(state.url) { mutableStateOf(state.url) }
    var token by rememberSaveable(state.token) { mutableStateOf(state.token) }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Giao dịch mới bắt từ thông báo được lưu trên máy trước, rồi tự gửi lên Google Sheet khi có mạng. " +
                "Cách tạo Webhook: tools/google-apps-script/README.md",
            style = MaterialTheme.typography.bodySmall,
        )
        OutlinedTextField(
            value = url, onValueChange = { url = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            label = { Text("Webhook URL (https://script.google.com/…/exec)") },
        )
        OutlinedTextField(
            value = token, onValueChange = { token = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            label = { Text("Mã bí mật SF_TOKEN (khuyên dùng)") }, visualTransformation = PasswordVisualTransformation(),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            if (state.url.isNotEmpty()) OutlinedButton(onClick = viewModel::syncNow) { Text("Đồng bộ ngay") }
            Button(onClick = { viewModel.save(url, token) }) { Text("Lưu") }
        }
        state.items.forEach { SyncRow(it) }
    }
}

@Composable
private fun SyncRow(item: SheetSyncItem) {
    val (label, color) = when (item.status) {
        SheetSyncStatus.SYNCED -> "Đã lên Sheet" to MaterialTheme.colorScheme.primary
        SheetSyncStatus.FAILED -> "Lỗi, sẽ thử lại" to MaterialTheme.colorScheme.error
        else -> "Chờ mạng" to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column {
        Text("${item.time} · ${Money.format(item.signedAmount, signed = true)}", style = MaterialTheme.typography.bodyMedium)
        Text("${item.label} — $label", style = MaterialTheme.typography.bodySmall, color = color, maxLines = 1)
    }
}
