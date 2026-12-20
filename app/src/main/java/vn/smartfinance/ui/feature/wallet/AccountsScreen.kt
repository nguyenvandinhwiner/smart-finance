package vn.smartfinance.ui.feature.wallet

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.finance.SavingMaturity
import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.ui.components.AdjustBalanceDialog
import vn.smartfinance.ui.components.AmountText
import vn.smartfinance.ui.components.BackTopBar
import vn.smartfinance.ui.components.CategoryBadge
import vn.smartfinance.ui.components.MessageDialog
import vn.smartfinance.ui.components.appZone
import vn.smartfinance.ui.theme.IncomeColor

/** Hộp thoại đang mở trên màn Ví/Tiết Kiệm. */
private sealed interface AccountDialog {
    data object Add : AccountDialog
    data class Withdraw(val item: AccountItem) : AccountDialog
    data class Options(val item: AccountItem) : AccountDialog
    data class Adjust(val item: AccountItem) : AccountDialog
    data class Rename(val item: AccountItem) : AccountDialog
    data class Delete(val item: AccountItem, val count: Int?) : AccountDialog
    data class Deposit(val item: AccountItem) : AccountDialog
    data class Settle(val item: AccountItem, val renew: Boolean = false) : AccountDialog
    data class EditTerms(val item: AccountItem) : AccountDialog
}

@Composable
fun AccountsScreen(onBack: () -> Unit, viewModel: AccountsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<AccountDialog?>(null) }
    val close = { dialog = null }
    val saving = state.type == AccountType.SAVING
    val title = if (saving) "Tiết Kiệm" else "Ví Thanh Toán"
    val now = remember { System.currentTimeMillis() }
    val matured = state.matured(now)
    // Sổ đã đáo hạn: tự mở hộp tất toán/gửi tiếp một lần cho mỗi sổ trong lần mở màn này.
    var prompted by remember { mutableStateOf(emptySet<Long>()) }
    LaunchedEffect(matured.map { it.account.id }, dialog) {
        val next = matured.firstOrNull { it.account.id !in prompted }
        if (dialog == null && next != null) {
            prompted = prompted + next.account.id
            dialog = AccountDialog.Settle(next)
        }
    }
    val askDelete: (AccountItem) -> Unit = { item ->
        dialog = AccountDialog.Delete(item, null)
        viewModel.countTransactions(item) { n -> if ((dialog as? AccountDialog.Delete)?.item == item) dialog = AccountDialog.Delete(item, n) }
    }

    Scaffold(
        topBar = { BackTopBar(title, "Ví", onBack) { TextButton(onClick = { dialog = AccountDialog.Add }) { Text(if (saving) "+ Gửi mới" else "+ Thêm") } } },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            item { TotalCard(state, title, saving, now) }
            if (saving) {
                items(state.active, key = { it.account.id }) { item ->
                    SavingCard(
                        item, matured = item in matured, now = now,
                        onWithdraw = { dialog = AccountDialog.Withdraw(item) }, onOptions = { dialog = AccountDialog.Options(item) },
                    )
                }
            } else {
                items(state.items, key = { it.account.id }) { item ->
                    WalletRow(
                        item, onAdjust = { dialog = AccountDialog.Adjust(item) }, onRename = { dialog = AccountDialog.Rename(item) },
                        onArchive = { viewModel.setArchived(item, !item.account.archived) }, onDelete = { askDelete(item) },
                    )
                }
            }
            if ((if (saving) state.active else state.items).isEmpty()) {
                item { Text("Chưa có tài khoản nào.", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
    dialog?.let { current ->
        if (current is AccountDialog.Options) {
            SavingOptionsDialog(current.item, onDismiss = close, onPick = { option ->
                val item = current.item
                when (option) {
                    SavingOption.DEPOSIT -> dialog = AccountDialog.Deposit(item)
                    SavingOption.EDIT_TERMS -> dialog = AccountDialog.EditTerms(item)
                    SavingOption.RENEW -> dialog = AccountDialog.Settle(item, renew = true)
                    SavingOption.RENAME -> dialog = AccountDialog.Rename(item)
                    SavingOption.ADJUST -> dialog = AccountDialog.Adjust(item)
                    SavingOption.DELETE -> askDelete(item)
                }
            })
        } else {
            AccountDialogHost(current, state, saving, viewModel, close)
        }
    }
    state.message?.let { MessageDialog("Thông báo", it, onDismiss = viewModel::dismissMessage) }
}

@Composable
private fun TotalCard(state: AccountsUiState, title: String, saving: Boolean, now: Long) {
    Card(Modifier.fillMaxWidth().padding(16.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text("Tổng $title", style = MaterialTheme.typography.labelLarge)
            Text(Money.format(state.total), style = MaterialTheme.typography.headlineSmall)
            if (saving) {
                val previews = state.active.mapNotNull { SavingMaturity.interestPreview(it.account, it.balance, now, appZone) }
                if (previews.isNotEmpty()) {
                    Text(
                        "Lãi đến nay +${Money.format(previews.sumOf { it.accrued })} · khi đáo hạn +${Money.format(previews.sumOf { it.atMaturity })}",
                        style = MaterialTheme.typography.bodySmall, color = IncomeColor,
                    )
                }
            }
        }
    }
}

@Composable
private fun AccountDialogHost(dialog: AccountDialog, state: AccountsUiState, saving: Boolean, viewModel: AccountsViewModel, close: () -> Unit) {
    when (dialog) {
        AccountDialog.Add -> AddAccountDialog(saving, state.wallets, onAdd = { viewModel.add(it, close) }, onDismiss = close)
        is AccountDialog.Withdraw -> WithdrawSavingDialog(
            dialog.item, state.wallets, onWithdraw = { viewModel.withdraw(dialog.item, it, close) }, onDismiss = close,
        )
        is AccountDialog.Adjust -> AdjustBalanceDialog(
            title = "Hiệu chỉnh số dư: ${dialog.item.account.name}", current = dialog.item.balance,
            currentText = "Số dư trong app: ${Money.format(dialog.item.balance)}", directions = null,
            onConfirm = { viewModel.adjust(dialog.item, it, close) }, onDismiss = close,
        )
        is AccountDialog.Rename -> RenameAccountDialog(dialog.item, onConfirm = { viewModel.rename(dialog.item, it, close) }, onDismiss = close)
        is AccountDialog.Delete -> DeleteAccountDialog(
            dialog.item, dialog.count,
            targets = (state.wallets + state.items).distinctBy { it.account.id }
                .filter { it.account.id != dialog.item.account.id && !it.account.archived },
            onConfirm = { viewModel.delete(dialog.item, it, close) }, onDismiss = close,
        )
        is AccountDialog.Settle -> SettleSavingDialog(
            dialog.item, state.wallets, renewByDefault = dialog.renew,
            onConfirm = { viewModel.settle(dialog.item, it, close) }, onDismiss = close,
        )
        is AccountDialog.EditTerms -> EditSavingTermsDialog(
            dialog.item, onConfirm = { viewModel.updateTerms(dialog.item, it, close) }, onDismiss = close,
        )
        is AccountDialog.Deposit -> DepositDialog(
            dialog.item, state.wallets,
            onConfirm = { from, amount, at -> viewModel.deposit(dialog.item, from, amount, at, close) }, onDismiss = close,
        )
        is AccountDialog.Options -> Unit
    }
}

/** Dòng ví thanh toán: số dư + menu Sửa số dư / Đổi tên / Lưu trữ / Xoá. */
@Composable
private fun WalletRow(item: AccountItem, onAdjust: () -> Unit, onRename: () -> Unit, onArchive: () -> Unit, onDelete: () -> Unit) {
    val account = item.account
    var menu by remember { mutableStateOf(false) }
    ListItem(
        leadingContent = { CategoryBadge(account.icon ?: "account_balance", account.name, account.color) },
        headlineContent = { Text(account.name) },
        supportingContent = if (account.archived) ({ Text("Đã lưu trữ") }) else null,
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AmountText(item.balance, signed = false)
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, contentDescription = "Tuỳ chọn ${account.name}") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        val pick: (() -> Unit) -> Unit = { action -> menu = false; action() }
                        if (!account.archived) DropdownMenuItem(text = { Text("Sửa số dư") }, onClick = { pick(onAdjust) })
                        DropdownMenuItem(text = { Text("Đổi tên") }, onClick = { pick(onRename) })
                        DropdownMenuItem(text = { Text(if (account.archived) "Khôi phục" else "Lưu trữ") }, onClick = { pick(onArchive) })
                        DropdownMenuItem(text = { Text("Xoá", color = MaterialTheme.colorScheme.error) }, onClick = { pick(onDelete) })
                    }
                }
            }
        },
    )
}
