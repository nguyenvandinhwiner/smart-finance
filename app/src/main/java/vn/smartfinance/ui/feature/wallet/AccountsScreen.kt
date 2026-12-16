package vn.smartfinance.ui.feature.wallet

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.ui.components.AmountText
import vn.smartfinance.ui.components.BackTopBar
import vn.smartfinance.ui.components.CategoryBadge
import vn.smartfinance.ui.components.MessageDialog
import vn.smartfinance.ui.components.formatDate

@Composable
fun AccountsScreen(onBack: () -> Unit, viewModel: AccountsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(false) }
    val saving = state.type == AccountType.SAVING
    val title = if (saving) "Tiết Kiệm" else "Ví Thanh Toán"

    Scaffold(
        topBar = { BackTopBar(title, "Tổng quan", onBack) { TextButton(onClick = { adding = true }) { Text("+ Thêm") } } },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            item {
                Card(Modifier.fillMaxWidth().padding(16.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Tổng $title", style = MaterialTheme.typography.labelLarge)
                        Text(Money.format(state.total), style = MaterialTheme.typography.headlineSmall)
                    }
                }
            }
            items(state.items, key = { it.account.id }) { item -> AccountRow(item, saving, viewModel) }
            if (state.items.isEmpty()) {
                item { Text("Chưa có tài khoản nào.", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
    if (adding) AddAccountDialog(saving, onAdd = viewModel::add, onDismiss = { adding = false })
    state.message?.let { MessageDialog("Thông báo", it, onDismiss = viewModel::dismissMessage) }
}

@Composable
private fun AccountRow(item: AccountItem, saving: Boolean, viewModel: AccountsViewModel) {
    val account = item.account
    val details = buildList {
        account.interestRateBps?.let { add("Lãi ${it / 100.0}%/năm") }
        account.termMonths?.let { add("Kỳ hạn $it tháng") }
        account.maturityAt?.let { add("Đáo hạn ${formatDate(it)}") }
        if (account.archived) add("Đã lưu trữ")
    }
    ListItem(
        leadingContent = { CategoryBadge(account.icon ?: if (saving) "savings" else "account_balance", account.name, account.color) },
        headlineContent = { Text(account.name) },
        supportingContent = details.takeIf { it.isNotEmpty() }?.let { { Text(it.joinToString(" · ")) } },
        trailingContent = {
            Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                AmountText(item.balance, signed = false)
                TextButton(onClick = { viewModel.setArchived(item, !account.archived) }) {
                    Text(if (account.archived) "Khôi phục" else "Lưu trữ")
                }
            }
        },
    )
}

@Composable
private fun AddAccountDialog(saving: Boolean, onAdd: (NewAccountInput) -> Unit, onDismiss: () -> Unit) {
    var input by remember { mutableStateOf(NewAccountInput("", "", "", "")) }
    val number = KeyboardOptions(keyboardType = KeyboardType.Number)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (saving) "Thêm sổ tiết kiệm" else "Thêm ví") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(input.name, { input = input.copy(name = it) }, label = { Text("Tên") }, singleLine = true)
                OutlinedTextField(
                    input.initialBalance, { input = input.copy(initialBalance = it) },
                    label = { Text("Số dư đầu (vd 5tr)") }, singleLine = true,
                )
                if (saving) {
                    OutlinedTextField(
                        input.ratePercent, { input = input.copy(ratePercent = it) },
                        label = { Text("Lãi suất %/năm") }, singleLine = true, keyboardOptions = number,
                    )
                    OutlinedTextField(
                        input.termMonths, { input = input.copy(termMonths = it) },
                        label = { Text("Kỳ hạn (tháng)") }, singleLine = true, keyboardOptions = number,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { onAdd(input); onDismiss() }) { Text("Thêm") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } },
    )
}
