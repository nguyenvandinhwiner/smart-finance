package vn.smartfinance.ui.feature.debt

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.finance.PersonDebt
import vn.smartfinance.ui.components.MessageDialog
import vn.smartfinance.ui.theme.ExpenseColor
import vn.smartfinance.ui.theme.IncomeColor

/** Điều hướng từ Sổ Nợ: thêm khoản vay mới (có thể điền sẵn đối tượng) và mở giao dịch để sửa. */
data class DebtBookActions(val addDebt: (person: String?) -> Unit, val editTransaction: (Long) -> Unit)

@Composable
fun DebtBookScreen(actions: DebtBookActions, viewModel: DebtBookViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var expanded by remember { mutableStateOf(setOf<String>()) }
    var repayment by remember { mutableStateOf<RepaymentTarget?>(null) }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = { actions.addDebt(null) }) { Icon(Icons.Filled.Add, contentDescription = "Thêm khoản vay/nợ") }
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Text("Sổ Nợ", style = MaterialTheme.typography.headlineSmall) }
            item { SummaryCard(state) }
            item {
                FilterChip(
                    selected = state.showSettled,
                    onClick = viewModel::toggleSettled,
                    label = { Text("Hiện cả người đã tất toán") },
                )
            }
            if (!state.loading && state.visiblePeople.isEmpty()) {
                item {
                    Text(
                        "Không có khoản nợ nào đang mở. Giao dịch Cho Vay / Thu Nợ / Đi Vay / Trả Nợ có ghi đối tượng sẽ tự gom vào đây.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(state.visiblePeople, key = { it.key }) { person ->
                PersonCard(
                    person = person,
                    expanded = person.key in expanded,
                    categoryNames = state.categoryNames,
                    onToggle = { expanded = if (person.key in expanded) expanded - person.key else expanded + person.key },
                    onRepay = { loan -> repayment = RepaymentTarget(person, loan) },
                    onLendMore = { actions.addDebt(person.displayName.takeIf { person.key.isNotEmpty() }) },
                    onEdit = actions.editTransaction,
                )
            }
        }
    }

    repayment?.let { target ->
        RepaymentDialog(
            target = target,
            wallets = state.wallets,
            defaultWalletId = viewModel.defaultWalletId(target.loan),
            onConfirm = { amount, walletId -> viewModel.record(target, amount, walletId) },
            onDismiss = { repayment = null },
        )
    }
    state.message?.let { MessageDialog("Sổ Nợ", it, onDismiss = viewModel::dismissMessage) }
}

@Composable
private fun SummaryCard(state: DebtBookUiState) {
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Còn phải thu", style = MaterialTheme.typography.labelMedium)
                Text(Money.format(state.summary.receivable), color = IncomeColor, style = MaterialTheme.typography.titleLarge)
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Text("Còn phải trả", style = MaterialTheme.typography.labelMedium)
                Text(Money.format(state.summary.payable), color = ExpenseColor, style = MaterialTheme.typography.titleLarge)
            }
        }
    }
}

@Composable
private fun PersonCard(
    person: PersonDebt,
    expanded: Boolean,
    categoryNames: Map<Long, String>,
    onToggle: () -> Unit,
    onRepay: (vn.smartfinance.domain.finance.DebtLoan) -> Unit,
    onLendMore: () -> Unit,
    onEdit: (Long) -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("👤 ${person.displayName}", style = MaterialTheme.typography.titleMedium)
                Text(
                    "${person.loans.size} khoản · ${if (expanded) "Thu gọn ▲" else "Xem lịch sử ▼"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutstandingLabel(person.outstanding)
        }
        if (expanded) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                person.loans.forEach { loan -> LoanBlock(loan, categoryNames, onRepay = { onRepay(loan) }, onEdit = onEdit) }
                androidx.compose.material3.TextButton(onClick = onLendMore) { Text("+ Thêm khoản mới với ${person.displayName}") }
            }
        }
    }
}

@Composable
fun OutstandingLabel(outstanding: Long) {
    Column(horizontalAlignment = Alignment.End) {
        when {
            outstanding > 0 -> {
                Text("Phải thu", style = MaterialTheme.typography.labelSmall)
                Text(Money.format(outstanding), color = IncomeColor, style = MaterialTheme.typography.titleSmall)
            }
            outstanding < 0 -> {
                Text("Phải trả", style = MaterialTheme.typography.labelSmall)
                Text(Money.format(-outstanding), color = ExpenseColor, style = MaterialTheme.typography.titleSmall)
            }
            else -> Text("Đã tất toán ✓", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
        }
    }
}
