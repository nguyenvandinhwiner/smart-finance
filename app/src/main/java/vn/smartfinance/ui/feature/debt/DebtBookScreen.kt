package vn.smartfinance.ui.feature.debt

import vn.smartfinance.ui.components.AdjustBalanceDialog
import vn.smartfinance.domain.finance.PersonDebt
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import vn.smartfinance.ui.components.ConfirmDialog
import vn.smartfinance.ui.components.MessageDialog
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.LaunchedEffect
import vn.smartfinance.ui.theme.ExpenseColor
import vn.smartfinance.ui.theme.IncomeColor

/** Điều hướng từ Sổ Nợ: thêm khoản vay mới (có thể điền sẵn đối tượng) và mở giao dịch để sửa. */
data class DebtBookActions(val addDebt: (person: String?) -> Unit, val editTransaction: (Long) -> Unit, val back: (() -> Unit)? = null)

@Composable
fun DebtBookScreen(actions: DebtBookActions, viewModel: DebtBookViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var expanded by remember { mutableStateOf(setOf<String>()) }
    var repayment by remember { mutableStateOf<RepaymentTarget?>(null) }
    var adjusting by remember { mutableStateOf<PersonDebt?>(null) }
    var deleting by remember { mutableStateOf<PersonDebt?>(null) }
    val snackbar = remember { SnackbarHostState() }
    UndoDeleteSnackbar(state.deleted, snackbar, onUndo = viewModel::undoDelete, onGone = viewModel::forgetDeleted)
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val people = state.matching(query)

    Scaffold(
        topBar = {
            DebtTopBar(
                onBack = actions.back, showSettled = state.showSettled, searching = searching, query = query,
                onToggleSettled = viewModel::toggleSettled, onQuery = { query = it },
                onToggleSearch = { searching = !searching; if (!searching) query = "" },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            FloatingActionButton(onClick = { actions.addDebt(null) }, shape = CircleShape) { Icon(Icons.Filled.Add, contentDescription = "Thêm khoản vay/nợ") }
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { DebtSummaryCard(state) }
            item { PeopleHeader(people.size) }
            if (!state.loading && people.isEmpty()) {
                item { Text(emptyText(query, state.showSettled), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            items(people, key = { it.key }) { person ->
                val isOpen = person.key in expanded
                val toggle = { expanded = if (isOpen) expanded - person.key else expanded + person.key }
                PersonDebtCard(
                    person = person, expanded = isOpen, categoryNames = state.categoryNames, onToggle = toggle,
                    onRepayPerson = {
                        val open = person.loans.filter { it.outstanding != 0L }
                        if (open.size == 1) repayment = RepaymentTarget(person, open.first()) else if (!isOpen) toggle()
                    },
                    onRepay = { loan -> repayment = RepaymentTarget(person, loan) },
                    onLendMore = { actions.addDebt(person.displayName.takeIf { person.key.isNotEmpty() }) },
                    onAdjust = { adjusting = person },
                    onDelete = { deleting = person },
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
    adjusting?.let { person ->
        val now = person.outstanding
        AdjustBalanceDialog(
            title = "Hiệu chỉnh số nợ: ${person.displayName}", current = now,
            currentText = when {
                now > 0 -> "Hiện còn phải thu ${Money.format(now)}"
                now < 0 -> "Hiện còn phải trả ${Money.format(-now)}"
                else -> "Hiện đã tất toán"
            },
            directions = "Họ nợ tôi" to "Tôi nợ họ",
            onConfirm = { viewModel.adjust(person, it) { adjusting = null } }, onDismiss = { adjusting = null },
        )
    }
    deleting?.let { person ->
        val count = person.loans.sumOf { it.entries.size }
        ConfirmDialog(
            title = "Xoá ${person.displayName}?",
            text = "Sẽ xoá $count giao dịch nợ ghi tên ${person.displayName} (cho vay, thu nợ, đi vay, trả nợ, hiệu chỉnh). " +
                "Số dư các ví sẽ tính lại như chưa từng có các giao dịch này. Có thể bấm \"Hoàn tác\" ngay sau khi xoá.",
            confirmLabel = "Xoá", onConfirm = { viewModel.delete(person) }, onDismiss = { deleting = null },
        )
    }
    state.message?.let { MessageDialog("Sổ Nợ", it, onDismiss = viewModel::dismissMessage) }
}

/** Thông báo "Đã xoá …" kèm nút Hoàn tác; hết hạn thì bỏ bản lưu tạm. */
@Composable
private fun UndoDeleteSnackbar(deleted: DeletedPerson?, host: SnackbarHostState, onUndo: () -> Unit, onGone: () -> Unit) {
    LaunchedEffect(deleted) {
        if (deleted == null) return@LaunchedEffect
        val result = host.showSnackbar("Đã xoá ${deleted.name} khỏi Sổ Nợ", actionLabel = "Hoàn tác", duration = SnackbarDuration.Long)
        if (result == SnackbarResult.ActionPerformed) onUndo() else onGone()
    }
}

private fun emptyText(query: String, showSettled: Boolean): String = when {
    query.isNotBlank() -> "Không có đối tượng nào khớp \"${query.trim()}\"."
    showSettled -> "Chưa có khoản vay/nợ nào."
    else -> "Không có khoản nợ nào đang mở. Giao dịch Cho Vay / Thu Nợ / Đi Vay / Trả Nợ có ghi đối tượng sẽ tự gom vào đây."
}

/** Tiêu đề + nút lọc (hiện cả người đã tất toán) + nút tìm theo tên đối tượng. */
@Composable
private fun DebtTopBar(
    onBack: (() -> Unit)?,
    showSettled: Boolean,
    searching: Boolean,
    query: String,
    onToggleSettled: () -> Unit,
    onQuery: (String) -> Unit,
    onToggleSearch: () -> Unit,
) {
    Column {
        Row(Modifier.fillMaxWidth().padding(start = if (onBack == null) 20.dp else 4.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            onBack?.let { IconButton(onClick = it) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Quay lại") } }
            Text("Sổ Nợ & Cho Vay", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            IconButton(onClick = onToggleSettled) {
                Icon(
                    Icons.Outlined.Tune,
                    contentDescription = if (showSettled) "Ẩn người đã tất toán" else "Hiện cả người đã tất toán",
                    tint = if (showSettled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                )
            }
            IconButton(onClick = onToggleSearch) {
                Icon(if (searching) Icons.Outlined.Close else Icons.Outlined.Search, contentDescription = if (searching) "Đóng tìm kiếm" else "Tìm đối tượng")
            }
        }
        if (searching) {
            OutlinedTextField(
                query, onQuery, singleLine = true, placeholder = { Text("Tìm theo tên người/đơn vị") },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun PeopleHeader(count: Int) {
    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("DANH SÁCH ĐỐI TƯỢNG", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Text(
                "($count người/đơn vị)", style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

/** Nhãn "Phải thu/Phải trả/Đã tất toán" ở từng khoản trong phần lịch sử. */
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
