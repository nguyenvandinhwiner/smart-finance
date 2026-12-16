package vn.smartfinance.ui.feature.addtx

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.usecase.EntryType
import vn.smartfinance.ui.components.BackTopBar
import vn.smartfinance.ui.components.ConfirmDialog
import vn.smartfinance.ui.components.MessageDialog

@Composable
fun AddTransactionScreen(onDone: () -> Unit, viewModel: AddTransactionViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }
    LaunchedEffect(state.done) { if (state.done) onDone() }

    Scaffold(
        topBar = {
            BackTopBar(if (state.isEdit) "Sửa giao dịch" else "Thêm giao dịch", "Huỷ", onDone) {
                if (state.isEdit) TextButton(onClick = { confirmDelete = true }) { Text("Xoá") }
            }
        },
    ) { padding ->
        if (state.loading) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TypeSelector(state, viewModel::setType)
            AmountField(state, viewModel::setAmount)
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ClassificationFields(state, viewModel)
                DateTimeButton(state.timestamp, viewModel::setTimestamp)
                if (state.type != EntryType.TRANSFER) {
                    TextWithSuggestions(
                        value = state.person,
                        onChange = viewModel::setPerson,
                        label = if (state.type == EntryType.DEBT) "Đối tượng (bắt buộc)" else "Đối tượng (tuỳ chọn)",
                        suggestions = state.people.filter { it.contains(state.person.trim(), ignoreCase = true) && it != state.person }.take(8),
                    )
                }
                TextWithSuggestions(state.note, viewModel::setNote, "Ghi chú", state.noteSuggestions, singleLine = false)
                TextWithSuggestions(
                    value = state.event,
                    onChange = viewModel::setEvent,
                    label = "Sự kiện (tuỳ chọn)",
                    suggestions = state.events.filter { it.contains(state.event.trim(), ignoreCase = true) && it != state.event }.take(8),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Không đưa vào báo cáo", Modifier.weight(1f))
                    Switch(checked = state.excludeFromReport, onCheckedChange = viewModel::setExclude)
                }
                Button(onClick = viewModel::save, enabled = !state.saving, modifier = Modifier.fillMaxWidth()) {
                    Text(if (state.saving) "Đang lưu…" else "Lưu")
                }
            }
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = "Xoá giao dịch?",
            text = "Giao dịch sẽ bị xoá khỏi sổ và không khôi phục được.",
            confirmLabel = "Xoá",
            onConfirm = viewModel::delete,
            onDismiss = { confirmDelete = false },
        )
    }
    state.error?.let { MessageDialog("Chưa lưu được", it, onDismiss = viewModel::dismissError) }
}

@Composable
private fun TypeSelector(state: AddTransactionUiState, onSelect: (EntryType) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(EntryType.entries.filter { !state.isEdit || it != EntryType.TRANSFER }) { type ->
            FilterChip(selected = state.type == type, onClick = { onSelect(type) }, label = { Text(type.label()) })
        }
    }
}

@Composable
private fun AmountField(state: AddTransactionUiState, onChange: (String) -> Unit) {
    val parsed = state.parsedAmount
    OutlinedTextField(
        value = state.amountText,
        onValueChange = onChange,
        label = { Text("Số tiền") },
        placeholder = { Text("vd 50k, 1,5tr, 120000") },
        singleLine = true,
        textStyle = TextStyle(fontSize = 28.sp),
        supportingText = {
            when {
                state.amountText.isBlank() -> Text("Gõ nhanh: k = nghìn, tr = triệu, tỷ")
                parsed == null -> Text("Không đọc được số tiền", color = MaterialTheme.colorScheme.error)
                else -> Text("= ${Money.format(parsed)}")
            }
        },
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
    )
}
