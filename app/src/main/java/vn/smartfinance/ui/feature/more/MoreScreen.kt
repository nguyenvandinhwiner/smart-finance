package vn.smartfinance.ui.feature.more

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Hành động của tab "Khác"; null = tính năng đang tắt (Feature Flag) ⇒ ẩn mục đó. */
data class MoreActions(
    val openSettings: () -> Unit,
    val openData: () -> Unit,
    val openInvest: (() -> Unit)?,
    val openFire: (() -> Unit)?,
    val openChat: (() -> Unit)?,
)

/** Tab "Khác": phân hệ nâng cao (Đầu Tư, FIRE, Hỏi đáp AI), Cài đặt, Dữ liệu. */
@Composable
fun MoreScreen(actions: MoreActions) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Text("Khác", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(16.dp))
        actions.openChat?.let { Entry("💬 Hỏi đáp AI", "Hỏi về chi tiêu, thu nhập, khoản nợ của bạn", it) }
        actions.openInvest?.let { Entry("📈 Đầu Tư", "Chứng khoán, tiết kiệm, vàng, crypto · Tài Sản Ròng Toàn Diện", it) }
        actions.openFire?.let { Entry("🏝️ Tự do Tài chính (FIRE)", "FI Number và số năm còn lại để đạt mục tiêu", it) }
        Entry("Cài Đặt", "Bật/tắt tính năng, danh mục, AI, kiểm tra phiên bản mới", actions.openSettings)
        Entry("Dữ Liệu", "Nhập/Xuất Excel, Google Drive, Sao lưu & Khôi phục", actions.openData)
    }
}

@Composable
private fun Entry(title: String, subtitle: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        trailingContent = { Text("›") },
        modifier = Modifier.clickable(onClick = onClick),
    )
    HorizontalDivider()
}
