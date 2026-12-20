package vn.smartfinance.ui.components

import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import vn.smartfinance.core.common.Money
import vn.smartfinance.ui.theme.ExpenseColor
import vn.smartfinance.ui.theme.IncomeColor
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Múi giờ hiển thị/nhập liệu: theo máy (dữ liệu Excel gốc là giờ Việt Nam). */
val appZone: ZoneId get() = ZoneId.systemDefault()

private val DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy")
private val DATE_TIME = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy")
private val TIME = DateTimeFormatter.ofPattern("HH:mm")

fun formatDate(millis: Long): String = Instant.ofEpochMilli(millis).atZone(appZone).format(DATE)
fun formatDateTime(millis: Long): String = Instant.ofEpochMilli(millis).atZone(appZone).format(DATE_TIME)
fun formatTime(millis: Long): String = Instant.ofEpochMilli(millis).atZone(appZone).format(TIME)

/** "Hôm nay", "Hôm qua" hoặc "Thứ Hai, 15/12/2026". */
fun dayLabel(date: LocalDate, today: LocalDate = LocalDate.now(appZone)): String = when (date) {
    today -> "Hôm nay"
    today.minusDays(1) -> "Hôm qua"
    else -> "${WEEKDAYS[date.dayOfWeek.value - 1]}, ${date.format(DATE)}"
}

private val WEEKDAYS = listOf("Thứ Hai", "Thứ Ba", "Thứ Tư", "Thứ Năm", "Thứ Sáu", "Thứ Bảy", "Chủ Nhật")

/** Số tiền tô màu: dương xanh, âm đỏ. */
@Composable
fun AmountText(amount: Long, modifier: Modifier = Modifier, signed: Boolean = true, bold: Boolean = true) {
    Text(
        Money.format(amount, signed),
        modifier = modifier,
        color = when {
            amount > 0 -> IncomeColor
            amount < 0 -> ExpenseColor
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
        style = MaterialTheme.typography.bodyLarge,
    )
}

/**
 * Thanh tiêu đề có mũi tên quay lại (theo mẫu `giao dien/`); [onBack] null = màn là một tab, không có nút lùi.
 * TopAppBar của Material 3 1.3 còn gắn nhãn experimental — gom opt-in vào một chỗ.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackTopBar(title: String, backLabel: String, onBack: (() -> Unit)?, actions: @Composable RowScope.() -> Unit = {}) {
    TopAppBar(
        title = { Text(title, fontWeight = FontWeight.Bold) },
        navigationIcon = {
            onBack?.let { IconButton(onClick = it) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Quay lại $backLabel") } }
        },
        actions = actions,
    )
}

/** Hộp chọn một mục trong danh sách (thay cho bottom sheet còn experimental). */
@Composable
fun <T> SinglePickerDialog(
    title: String,
    options: List<T>,
    selected: T?,
    label: (T) -> String,
    onPick: (T) -> Unit,
    onDismiss: () -> Unit,
    supporting: ((T) -> String?)? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                items(options) { option ->
                    ListItem(
                        headlineContent = { Text(label(option)) },
                        supportingContent = supporting?.invoke(option)?.let { { Text(it) } },
                        leadingContent = { RadioButton(selected = option == selected, onClick = null) },
                        modifier = Modifier.clickable { onPick(option); onDismiss() },
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Đóng") } },
    )
}

@Composable
fun ConfirmDialog(title: String, text: String, confirmLabel: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = { onConfirm(); onDismiss() }) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } },
    )
}
