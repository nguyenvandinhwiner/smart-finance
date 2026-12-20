package vn.smartfinance.ui.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import vn.smartfinance.domain.finance.MoneyFlow
import vn.smartfinance.domain.finance.TransactionFilter
import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.model.Category
import vn.smartfinance.ui.components.CategoryPickerDialog
import vn.smartfinance.ui.components.SinglePickerDialog

private enum class Picker { WALLET, CATEGORY, EVENT }

/** Bộ lọc đa điều kiện: Thu/Chi, Ví, Danh mục Cha/Con, Sự kiện, Chờ ghi chú. Khoảng thời gian chọn ở hàng chip. */
@Composable
fun HomeFilterDialog(state: HomeUiState, onApply: (TransactionFilter) -> Unit, onDismiss: () -> Unit) {
    var draft by remember { mutableStateOf(state.filter) }
    var picker by remember { mutableStateOf<Picker?>(null) }
    val wallets = state.accounts.values.sortedBy { it.sortOrder }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Bộ lọc") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                FlowField(draft.flow) { draft = draft.copy(flow = it) }
                FilterField("Ví", state.accounts[draft.walletId]?.name) { picker = Picker.WALLET }
                FilterField("Danh mục (cha gồm cả con)", state.categoriesById[draft.categoryId]?.let { categoryLabel(it, state) }) {
                    picker = Picker.CATEGORY
                }
                FilterField("Sự kiện", draft.event) { picker = Picker.EVENT }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Chỉ giao dịch chờ bổ sung ghi chú", Modifier.weight(1f))
                    Switch(checked = draft.pendingOnly, onCheckedChange = { draft = draft.copy(pendingOnly = it) })
                }
            }
        },
        confirmButton = { TextButton(onClick = { onApply(draft); onDismiss() }) { Text("Áp dụng") } },
        dismissButton = {
            TextButton(onClick = { draft = TransactionFilter(period = draft.period, query = draft.query, sort = draft.sort) }) { Text("Đặt lại") }
        },
    )

    when (picker) {
        Picker.WALLET -> SinglePickerDialog<Account?>(
            title = "Chọn ví",
            options = listOf<Account?>(null) + wallets,
            selected = state.accounts[draft.walletId],
            label = { it?.name ?: "Tất cả ví" },
            onPick = { draft = draft.copy(walletId = it?.id) },
            onDismiss = { picker = null },
        )
        Picker.CATEGORY -> CategoryPickerDialog(
            categories = state.categories,
            selectedId = draft.categoryId,
            allowAll = true,
            onPick = { draft = draft.copy(categoryId = it) },
            onDismiss = { picker = null },
        )
        Picker.EVENT -> SinglePickerDialog<String?>(
            title = "Chọn sự kiện",
            options = listOf<String?>(null) + state.events,
            selected = draft.event,
            label = { it ?: "Tất cả sự kiện" },
            onPick = { draft = draft.copy(event = it) },
            onDismiss = { picker = null },
        )
        null -> Unit
    }
}

private fun categoryLabel(category: Category, state: HomeUiState): String {
    val parent = category.parentId?.let { state.categoriesById[it] }
    return if (parent == null) "${category.name} (cả nhóm)" else "${parent.name} › ${category.name}"
}

@Composable
private fun FlowField(selected: MoneyFlow, onSelect: (MoneyFlow) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Text("Loại giao dịch", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MoneyFlow.entries.forEach { flow ->
                FilterChip(selected = selected == flow, onClick = { onSelect(flow) }, label = { Text(flow.label()) })
            }
        }
    }
}

fun MoneyFlow.label(): String = when (this) {
    MoneyFlow.ALL -> "Tất cả"
    MoneyFlow.EXPENSE -> "Khoản chi"
    MoneyFlow.INCOME -> "Khoản thu"
}

@Composable
private fun FilterField(label: String, value: String?, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) { Text(value ?: "Tất cả") }
    }
}
