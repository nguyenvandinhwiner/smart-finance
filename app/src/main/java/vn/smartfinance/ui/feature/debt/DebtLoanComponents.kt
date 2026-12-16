package vn.smartfinance.ui.feature.debt

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.finance.DebtEntry
import vn.smartfinance.domain.finance.DebtLoan
import vn.smartfinance.domain.model.Account
import vn.smartfinance.ui.components.AmountText
import vn.smartfinance.ui.components.SinglePickerDialog
import vn.smartfinance.ui.components.formatDate
import vn.smartfinance.ui.components.label
import kotlin.math.abs

/** Một khoản: mã `__transaction__`, gốc, còn lại, lịch sử từng lần vay/trả và nút ghi nhận trả nợ. */
@Composable
fun LoanBlock(loan: DebtLoan, categoryNames: Map<Long, String>, onRepay: () -> Unit, onEdit: (Long) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        HorizontalDivider()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    loan.code?.let { "Khoản #$it" } ?: "Khoản không mã",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    "Từ ${formatDate(loan.openedAt)} · Gốc ${Money.format(abs(loan.principal))}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutstandingLabel(loan.outstanding)
        }
        loan.entries.forEach { entry -> EntryRow(entry, categoryNames) { onEdit(entry.transaction.id) } }
        if (loan.outstanding != 0L) {
            Button(onClick = onRepay, modifier = Modifier.fillMaxWidth()) {
                Text(if (loan.outstanding > 0) "Ghi nhận thu nợ" else "Ghi nhận trả nợ")
            }
        }
    }
}

@Composable
private fun EntryRow(entry: DebtEntry, categoryNames: Map<Long, String>, onClick: () -> Unit) {
    val tx = entry.transaction
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                "${formatDate(tx.timestamp)} · ${categoryNames[tx.categoryId] ?: entry.kind.label()}",
                style = MaterialTheme.typography.bodyMedium,
            )
            tx.note?.takeIf(String::isNotBlank)?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
            }
        }
        AmountText(tx.amount, bold = false)
    }
}

/** Hộp xác nhận: số tiền điền sẵn bằng số còn lại, ví mặc định là ví của giao dịch gốc. */
@Composable
fun RepaymentDialog(
    target: RepaymentTarget,
    wallets: List<Account>,
    defaultWalletId: Long?,
    onConfirm: (amount: String, walletId: Long?) -> Unit,
    onDismiss: () -> Unit,
) {
    val remaining = abs(target.loan.outstanding)
    var amount by remember { mutableStateOf(Money.format(remaining).removeSuffix(" ₫")) }
    var walletId by remember { mutableStateOf(defaultWalletId) }
    var picking by remember { mutableStateOf(false) }
    val receivable = target.loan.outstanding > 0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (receivable) "Thu nợ từ ${target.person.displayName}" else "Trả nợ cho ${target.person.displayName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Còn lại: ${Money.format(remaining)}${target.loan.code?.let { " · Khoản #$it" } ?: ""}")
                OutlinedTextField(amount, { amount = it }, label = { Text("Số tiền (vd 500k)") }, singleLine = true)
                OutlinedButton(onClick = { picking = true }, modifier = Modifier.fillMaxWidth()) {
                    Text((if (receivable) "Nhận vào: " else "Trả từ: ") + (wallets.firstOrNull { it.id == walletId }?.name ?: "Chọn ví"))
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(amount, walletId); onDismiss() }) { Text("Ghi nhận") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } },
    )
    if (picking) {
        SinglePickerDialog(
            title = "Chọn ví",
            options = wallets,
            selected = wallets.firstOrNull { it.id == walletId },
            label = { it.name },
            onPick = { walletId = it.id },
            onDismiss = { picking = false },
        )
    }
}
