package vn.smartfinance.ui.feature.more

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.smartfinance.ui.components.ConfirmDialog
import vn.smartfinance.ui.components.MessageDialog
import vn.smartfinance.ui.components.restartApp

/** Dòng "Tài khoản: <tên>" + nút Đăng xuất ở đầu tab Cài đặt (D99). */
@Composable
fun AppAccountRow(viewModel: LogoutViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var confirm by remember { mutableStateOf(false) }
    LaunchedEffect(state.loggedOut) { if (state.loggedOut) context.restartApp() }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text("Tài khoản", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(state.username, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        OutlinedButton(onClick = { confirm = true }, enabled = !state.busy) {
            if (state.busy) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
            else Text("Đăng xuất", color = MaterialTheme.colorScheme.error)
        }
    }
    if (confirm) {
        ConfirmDialog(
            title = "Đăng xuất ${state.username}?",
            text = "Dữ liệu của tài khoản vẫn lưu trên máy và được đồng bộ lên Google Drive trước khi đăng xuất (nếu đã kết nối). " +
                "Sau đó người khác có thể đăng nhập bằng tài khoản của họ.",
            confirmLabel = "Đăng xuất",
            onConfirm = viewModel::logout,
            onDismiss = { confirm = false },
        )
    }
    state.syncError?.let { reason ->
        AlertDialog(
            onDismissRequest = viewModel::dismiss,
            title = { Text("Chưa đồng bộ được lên Drive") },
            text = { Text("$reason\n\nVẫn đăng xuất? Dữ liệu vẫn nằm trên máy, lần đăng nhập sau có thể đồng bộ lại.") },
            confirmButton = { TextButton(onClick = viewModel::logoutWithoutSync) { Text("Vẫn đăng xuất") } },
            dismissButton = { TextButton(onClick = viewModel::dismiss) { Text("Huỷ") } },
        )
    }
    state.error?.let { MessageDialog("Đăng xuất", it, onDismiss = viewModel::dismiss) }
}
