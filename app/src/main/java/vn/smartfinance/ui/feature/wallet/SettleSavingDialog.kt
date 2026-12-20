package vn.smartfinance.ui.feature.wallet

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.finance.SavingMaturity
import vn.smartfinance.ui.components.ChoiceChips
import vn.smartfinance.ui.components.MoneyField
import vn.smartfinance.ui.components.appZone
import vn.smartfinance.ui.components.formatDate

/** Nhập ở hộp Tất toán: lãi thực nhận, gửi tiếp (lãi suất, kỳ hạn mới) hay rút hết, ví nhận. */
data class SettleInput(
    val interest: String,
    val renew: Boolean,
    val ratePercent: String,
    val termMonths: String,
    val interestToWallet: Boolean,
    val walletId: Long?,
)

/**
 * Tất toán sổ tiết kiệm: tự điền lãi ước tính của kỳ vừa qua (sửa theo số ngân hàng trả); "Gửi tiếp" mặc định
 * khi sổ đã đáo hạn để cập nhật lãi suất và kỳ hạn mới, hoặc "Rút hết về ví".
 */
@Composable
fun SettleSavingDialog(
    item: AccountItem,
    wallets: List<AccountItem>,
    onConfirm: (SettleInput) -> Unit,
    onDismiss: () -> Unit,
    renewByDefault: Boolean = false,
) {
    val account = item.account
    val now = remember { System.currentTimeMillis() }
    val matured = SavingMaturity.isMatured(account, now)
    var input by remember(account.id) {
        val estimate = SavingMaturity.estimatedInterest(account, item.balance, now, appZone)
        mutableStateOf(
            SettleInput(
                interest = estimate.takeIf { it > 0 }?.toString().orEmpty(), renew = matured || renewByDefault,
                ratePercent = account.interestRateBps?.let { (it / 100.0).toString().removeSuffix(".0").replace('.', ',') }.orEmpty(),
                termMonths = account.termMonths?.toString().orEmpty(), interestToWallet = false, walletId = wallets.firstOrNull()?.account?.id,
            ),
        )
    }
    val interest = Money.parse(input.interest) ?: 0L
    val needsWallet = !input.renew || input.interestToWallet
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (matured) "Sổ \"${account.name}\" đã đáo hạn" else "Tất toán \"${account.name}\"") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val due = account.maturityAt?.let { " · đáo hạn ${formatDate(it)}" }.orEmpty()
                Text("Gốc ${Money.format(item.balance)}$due", style = MaterialTheme.typography.bodyMedium)
                MoneyField(input.interest, { input = input.copy(interest = it) }, "Tiền lãi nhận được")
                Text("Tự tính theo lãi suất cũ — sửa lại đúng số ngân hàng trả.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                ChoiceChips(listOf(true to "Gửi tiếp kỳ mới", false to "Rút hết về ví"), input.renew) { input = input.copy(renew = it) }
                if (input.renew) RenewFields(input) { input = it }
                else Text("Chuyển ${Money.format(item.balance + interest)} về ví, sổ được lưu trữ.", style = MaterialTheme.typography.bodyMedium)
                if (needsWallet) {
                    Text("Ví nhận", style = MaterialTheme.typography.labelLarge)
                    SourceWalletChips(wallets, input.walletId ?: NO_SOURCE, allowNone = false) { input = input.copy(walletId = it) }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(input) }) { Text(if (input.renew) "Gửi tiếp" else "Tất toán") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Để sau") } },
    )
}

@Composable
private fun RenewFields(input: SettleInput, onChange: (SettleInput) -> Unit) {
    OutlinedTextField(
        input.ratePercent, { onChange(input.copy(ratePercent = it)) }, label = { Text("Lãi suất mới %/năm") }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )
    OutlinedTextField(
        input.termMonths, { onChange(input.copy(termMonths = it.filter(Char::isDigit).take(3))) }, label = { Text("Kỳ hạn mới (tháng)") },
        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
    Row(
        Modifier.fillMaxWidth().toggleable(input.interestToWallet, role = Role.Checkbox) { onChange(input.copy(interestToWallet = it)) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = input.interestToWallet, onCheckedChange = null)
        Text("Rút tiền lãi về ví (không nhập vào gốc)")
    }
}
