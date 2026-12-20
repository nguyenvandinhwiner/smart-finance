package vn.smartfinance.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import vn.smartfinance.core.common.Money
import kotlin.math.abs

/**
 * Nhập số dư mới. [directions] khác null (Sổ Nợ) ⇒ nhập số không âm và chọn chiều
 * (thứ nhất = dương, thứ hai = âm); null ⇒ nhập được số âm ("-500k") cho ví thấu chi.
 */
@Composable
fun AdjustBalanceDialog(
    title: String,
    current: Long,
    currentText: String,
    directions: Pair<String, String>?,
    onConfirm: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf("") }
    var positive by remember { mutableStateOf(current >= 0) }
    val parsed = Money.parseSigned(text)?.let { if (directions != null) (if (positive) abs(it) else -abs(it)) else it }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(currentText, style = MaterialTheme.typography.bodyMedium)
                directions?.let { (plus, minus) -> ChoiceChips(listOf(true to plus, false to minus), positive) { positive = it } }
                OutlinedTextField(
                    text, { text = it }, singleLine = true,
                    label = { Text(if (directions != null) "Số còn lại mới (vd 2tr, 0 = tất toán)" else "Số dư mới (vd 5tr, -200k)") },
                    isError = text.isNotBlank() && parsed == null,
                )
                parsed?.let { target ->
                    val delta = target - current
                    Text(
                        if (delta == 0L) "Không đổi" else "Chênh lệch ${if (delta > 0) "+" else "−"}${Money.format(abs(delta))} — ghi thành giao dịch \"Điều chỉnh số dư\", không tính vào thu/chi.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { parsed?.let(onConfirm) }, enabled = parsed != null && parsed != current) { Text("Lưu") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } },
    )
}
