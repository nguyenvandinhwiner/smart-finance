package vn.smartfinance.ui.feature.more

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.smartfinance.ui.components.ConfirmDialog
import vn.smartfinance.ui.components.MessageDialog
import vn.smartfinance.ui.components.rememberDriveAuthorization

/** Hành động của tab "Cài đặt"; null = tính năng đang tắt (Feature Flag) ⇒ ẩn mục đó. */
data class MoreActions(
    val openSettings: () -> Unit,
    val openData: () -> Unit,
    val openSecurity: () -> Unit,
    val openGuide: () -> Unit,
    val openBudget: () -> Unit,
    val openDebt: (() -> Unit)?,
    val openFire: (() -> Unit)?,
    val openSuggest: (() -> Unit)?,
)

/** Tab "Cài đặt": tài khoản app (đăng xuất), tài khoản Google, Ngân sách, Sổ Nợ, công cụ nâng cao, bảo mật, tuỳ chỉnh và dữ liệu. */
@Composable
fun MoreScreen(actions: MoreActions, viewModel: MoreViewModel = hiltViewModel()) {
    val account by viewModel.account.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        Text("Cài đặt", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(16.dp))
        AppAccountRow()
        AccountCard(account, viewModel)
        Group("Quản lý")
        Entry("Ngân sách", "Hạn mức chi theo tháng và tiến độ từng danh mục", actions.openBudget)
        actions.openDebt?.let { Entry("Sổ Nợ & Cho Vay", "Ai đang nợ bạn, bạn đang nợ ai, ghi nhận trả nợ", it) }
        val tools = listOfNotNull(
            actions.openSuggest?.let { Triple("Gợi ý thông minh (AI)", "Danh mục cha–con và ngân sách hợp với cách bạn chi tiêu", it) },
            actions.openFire?.let { Triple("Tự do tài chính (FIRE)", "Số tiền cần có và số năm còn lại để đạt mục tiêu", it) },
        )
        if (tools.isNotEmpty()) {
            Group("Công cụ")
            tools.forEach { (title, subtitle, open) -> Entry(title, subtitle, open) }
        }
        Group("Ứng dụng")
        Entry("Bảo mật", if (account.pinEnabled) "Khoá mã PIN đang bật" else "Chưa đặt mã PIN cho app", actions.openSecurity)
        Entry("Dữ liệu", "Nhập/xuất Excel, Google Drive, sao lưu và khôi phục", actions.openData)
        Entry("Tuỳ chỉnh", "Bật/tắt tính năng, danh mục, AI, kiểm tra phiên bản mới", actions.openSettings)
        Group("Trợ giúp")
        Entry("Hướng dẫn sử dụng", "Cách dùng từng tính năng, có giọng đọc tiếng Việt", actions.openGuide)
    }
    message?.let { MessageDialog("Tài khoản Google", it, onDismiss = viewModel::dismissMessage) }
}

@Composable
private fun AccountCard(account: MoreAccountState, viewModel: MoreViewModel) {
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    var confirmSignOut by remember { mutableStateOf(false) }
    val signIn = rememberDriveAuthorization(viewModel::onSignedIn, viewModel::showMessage)
    val signedIn = account.connected
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Avatar(account.email.takeIf { signedIn }, signedIn)
                Column(Modifier.weight(1f)) {
                    Text(if (signedIn) account.email ?: "Đã kết nối Google Drive" else "Chưa đăng nhập Google",
                        style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        if (signedIn) "Sao lưu Excel lên Google Drive của bạn" else "Đăng nhập để sao lưu lên Google Drive",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (signedIn) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = signIn, enabled = !busy, modifier = Modifier.weight(1f)) { Text("Đổi tài khoản") }
                    TextButton(onClick = { confirmSignOut = true }, enabled = !busy, modifier = Modifier.weight(1f)) {
                        Text("Ngắt kết nối", color = MaterialTheme.colorScheme.error)
                    }
                }
            } else {
                Button(onClick = signIn, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Đăng nhập Google") }
            }
        }
    }
    if (confirmSignOut) {
        ConfirmDialog(
            title = "Ngắt kết nối Google?",
            text = "App sẽ ngừng sao lưu lên Google Drive${account.email?.let { " của $it" }.orEmpty()}. Dữ liệu trên máy và tệp đã sao lưu trên Drive vẫn giữ nguyên.",
            confirmLabel = "Ngắt kết nối",
            onConfirm = viewModel::signOut,
            onDismiss = { confirmSignOut = false },
        )
    }
}

@Composable
private fun Avatar(email: String?, signedIn: Boolean) {
    Box(
        Modifier.size(44.dp).clip(CircleShape)
            .background(if (signedIn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            email?.firstOrNull()?.uppercase() ?: if (signedIn) "G" else "?",
            style = MaterialTheme.typography.titleMedium,
            color = if (signedIn) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Group(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 4.dp),
    )
}

@Composable
private fun Entry(title: String, subtitle: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        trailingContent = { Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.background),
        modifier = Modifier.clickable(onClick = onClick),
    )
    HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
}
