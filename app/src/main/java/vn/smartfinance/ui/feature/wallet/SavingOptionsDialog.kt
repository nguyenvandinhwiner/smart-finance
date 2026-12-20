package vn.smartfinance.ui.feature.wallet

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Percent
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

/** Việc sửa một sổ tiết kiệm, mở từ nút "Tùy chọn". */
enum class SavingOption(val label: String, val icon: ImageVector) {
    DEPOSIT("Gửi thêm", Icons.Outlined.Add),
    EDIT_TERMS("Sửa lãi suất / kỳ hạn / ngày gửi", Icons.Outlined.Percent),
    RENEW("Gửi tiếp kỳ mới", Icons.Outlined.Autorenew),
    RENAME("Đổi tên", Icons.Outlined.Edit),
    ADJUST("Sửa số dư", Icons.Outlined.Tune),
    DELETE("Xoá", Icons.Outlined.Delete),
}

@Composable
fun SavingOptionsDialog(item: AccountItem, onPick: (SavingOption) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(item.account.name) },
        text = {
            Column {
                SavingOption.entries.forEach { option ->
                    val tint = if (option == SavingOption.DELETE) MaterialTheme.colorScheme.error else Color.Unspecified
                    ListItem(
                        headlineContent = { Text(option.label, color = tint) },
                        leadingContent = { Icon(option.icon, contentDescription = null, tint = if (tint == Color.Unspecified) MaterialTheme.colorScheme.onSurfaceVariant else tint) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable { onPick(option) },
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Đóng") } },
    )
}
