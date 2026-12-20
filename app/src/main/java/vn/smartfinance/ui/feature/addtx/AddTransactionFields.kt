package vn.smartfinance.ui.feature.addtx

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.usecase.EntryType
import vn.smartfinance.domain.usecase.SaveTransactionUseCase
import vn.smartfinance.ui.components.CategoryPickerDialog
import vn.smartfinance.ui.components.SinglePickerDialog
import vn.smartfinance.ui.components.appZone
import vn.smartfinance.ui.components.formatDateTime
import java.time.Instant
import java.time.LocalDateTime

private enum class FieldPicker { CATEGORY, WALLET, TO_WALLET }

/** Danh mục 2 cấp + Ví (hoặc Từ ví/Đến ví khi chuyển khoản nội bộ). */
@Composable
fun ClassificationFields(state: AddTransactionUiState, viewModel: AddTransactionViewModel) {
    var picker by remember { mutableStateOf<FieldPicker?>(null) }
    val transfer = state.type == EntryType.TRANSFER
    if (!transfer) {
        val category = state.category
        val label = when {
            category == null -> "Chọn danh mục"
            state.parentCategory != null -> "${state.parentCategory?.name} › ${category.name}"
            else -> category.name
        }
        PickerButton("Danh mục", label) { picker = FieldPicker.CATEGORY }
    }
    PickerButton(walletLabel(state), state.wallets.nameOf(state.walletId)) { picker = FieldPicker.WALLET }
    if (transfer) PickerButton("Đến ví", state.wallets.nameOf(state.toWalletId)) { picker = FieldPicker.TO_WALLET }

    when (picker) {
        FieldPicker.CATEGORY -> CategoryPickerDialog(
            categories = state.categories,
            selectedId = state.categoryId,
            accepts = { state.type.accepts(it) },
            onPick = viewModel::setCategory,
            onDismiss = { picker = null },
        )
        FieldPicker.WALLET -> WalletPicker(state.wallets, state.walletId, viewModel::setWallet) { picker = null }
        FieldPicker.TO_WALLET -> WalletPicker(state.wallets.filter { it.id != state.walletId }, state.toWalletId, viewModel::setToWallet) {
            picker = null
        }
        null -> Unit
    }
}

/** Nói rõ tiền ra/vào ví nào: Chi, Cho vay, Trả nợ ⇒ "Trừ từ ví"; Thu, Đi vay, Thu nợ ⇒ "Nhận vào ví". */
private fun walletLabel(state: AddTransactionUiState): String = when {
    state.type == EntryType.TRANSFER -> "Từ ví"
    state.category?.kind?.let { SaveTransactionUseCase.isPositive(it, state.type) } ?: (state.type == EntryType.INCOME) -> "Nhận vào ví"
    else -> "Trừ từ ví"
}

private fun List<Account>.nameOf(id: Long?): String = firstOrNull { it.id == id }?.name ?: "Chọn ví"

@Composable
private fun WalletPicker(wallets: List<Account>, selected: Long?, onPick: (Long) -> Unit, onDismiss: () -> Unit) {
    SinglePickerDialog(
        title = "Chọn ví",
        options = wallets,
        selected = wallets.firstOrNull { it.id == selected },
        label = { it.name },
        onPick = { onPick(it.id) },
        onDismiss = onDismiss,
    )
}

@Composable
fun PickerButton(label: String, value: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) { Text(value) }
    }
}

/** Chọn ngày rồi giờ bằng hộp thoại của hệ thống (DatePicker của Material 3 1.3 còn experimental). */
@Composable
fun DateTimeButton(timestamp: Long, onChange: (Long) -> Unit) {
    val context = LocalContext.current
    PickerButton("Thời gian", formatDateTime(timestamp)) {
        val current = LocalDateTime.ofInstant(Instant.ofEpochMilli(timestamp), appZone)
        DatePickerDialog(context, { _, year, month, day ->
            TimePickerDialog(context, { _, hour, minute ->
                val picked = LocalDateTime.of(year, month + 1, day, hour, minute)
                onChange(picked.atZone(appZone).toInstant().toEpochMilli())
            }, current.hour, current.minute, true).show()
        }, current.year, current.monthValue - 1, current.dayOfMonth).show()
    }
}

/** Ô nhập kèm hàng gợi ý bấm để điền (ghi chú từ lịch sử, đối tượng, sự kiện). */
@Composable
fun TextWithSuggestions(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    suggestions: List<String>,
    singleLine: Boolean = true,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            label = { Text(label) },
            singleLine = singleLine,
            maxLines = if (singleLine) 1 else 3,
            modifier = Modifier.fillMaxWidth(),
        )
        if (suggestions.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(suggestions) { suggestion ->
                    AssistChip(onClick = { onChange(suggestion) }, label = { Text(suggestion, maxLines = 1) })
                }
            }
        }
    }
}
