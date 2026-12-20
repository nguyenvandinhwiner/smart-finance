package vn.smartfinance.ui.feature.data

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import vn.smartfinance.domain.model.StorageMode
import vn.smartfinance.ui.components.rememberDriveAuthorization
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
internal fun ExcelSection(state: DataUiState, actions: DataActions) {
    SectionCard(
        title = "Excel (finance_assist_records.xlsx)",
        subtitle = "11 cột chuẩn. Nhập lại cùng tệp sẽ không tạo giao dịch trùng.",
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = actions.importExcel, enabled = state.busy == null, modifier = Modifier.weight(1f)) {
                Text("Nhập từ Excel")
            }
            Button(onClick = actions.exportExcel, enabled = state.busy == null, modifier = Modifier.weight(1f)) {
                Text("Xuất ra Excel")
            }
        }
    }
}

@Composable
internal fun DriveSection(state: DataUiState, viewModel: DataViewModel) {
    val authorize = rememberDriveAuthorization(viewModel::onDriveAuthorized, viewModel::onDriveAuthFailed)
    val connected = state.drive.storageMode == StorageMode.GOOGLE_DRIVE
    val idle = state.busy == null
    SectionCard(
        title = "Google Drive",
        subtitle = if (connected) {
            "Đã kết nối ${state.drive.accountEmail.orEmpty()} · Lần đồng bộ cuối: ${formatTime(state.drive.lastSyncAt)}" +
                " · Tự đồng bộ 15 phút sau khi có giao dịch mới"
        } else {
            "Đang ở chế độ chỉ lưu trên máy. Kết nối tài khoản Google của bạn để sao lưu tệp Excel."
        },
    ) {
        OutlinedTextField(
            value = state.folderInput,
            onValueChange = viewModel::setFolderInput,
            label = { Text("Thư mục trên Drive") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        if (state.folderInput.trim() != state.drive.folderPath) {
            TextButton(onClick = viewModel::saveFolder, enabled = idle) { Text("Lưu thư mục") }
        }
        if (connected) {
            Text(
                "Khi đồng bộ: tệp cũ được đổi tên thành finance_assist_records_backup.xlsx, tải tệp mới lên " +
                    "và chỉ giữ 1 bản backup gần nhất.",
                style = MaterialTheme.typography.bodySmall,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(onClick = viewModel::syncNow, enabled = idle, modifier = Modifier.weight(1f)) { Text("Đồng bộ ngay") }
                OutlinedButton(onClick = viewModel::importFromDrive, enabled = idle, modifier = Modifier.weight(1f)) {
                    Text("Nhập từ Drive")
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = authorize, enabled = idle) { Text("Đổi tài khoản") }
                TextButton(onClick = viewModel::disconnect, enabled = idle) { Text("Đăng xuất") }
            }
        } else {
            Button(onClick = authorize, enabled = idle, modifier = Modifier.fillMaxWidth()) { Text("Đăng nhập Google") }
        }
    }
}

@Composable
internal fun BackupSection(state: DataUiState, actions: DataActions) {
    SectionCard(
        title = "Sao lưu & Khôi phục toàn bộ (.zip)",
        subtitle = "Toàn bộ hồ sơ, ví, danh mục, giao dịch — mã hoá bằng mật khẩu. Dùng để chuyển sang điện thoại mới.",
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(onClick = actions.createBackup, enabled = state.busy == null, modifier = Modifier.weight(1f)) {
                Text("Sao lưu")
            }
            OutlinedButton(onClick = actions.restoreBackup, enabled = state.busy == null, modifier = Modifier.weight(1f)) {
                Text("Khôi phục")
            }
        }
        Text(
            "Khôi phục sẽ THAY THẾ toàn bộ dữ liệu hiện tại trên máy này.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }
}

private val TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy")

private fun formatTime(epochMillis: Long?): String =
    epochMillis?.let { TIME_FORMAT.format(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault())) } ?: "chưa có"
