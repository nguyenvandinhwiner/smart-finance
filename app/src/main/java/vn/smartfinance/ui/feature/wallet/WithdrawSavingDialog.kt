package vn.smartfinance.ui.feature.wallet

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.finance.SavingMaturity
import vn.smartfinance.ui.components.MoneyField
import vn.smartfinance.ui.components.appZone
import vn.smartfinance.ui.components.formatDate
import vn.smartfinance.ui.theme.WarningColor

/** Nhập ở hộp Rút: số tiền, tiền lãi nhận kèm, ví nhận, ngày rút. */
data class WithdrawInput(val amount: String, val interest: String, val toWalletId: Long?, val at: Long)

/**
 * Rút tiền khỏi một sổ: một phần hoặc "Rút hết". Lãi tự tính (trước hạn 1%/năm trên số tiền rút; từ ngày đáo hạn theo
 * lãi suất của sổ), sửa được theo số ngân hàng trả.
 */
@Composable
fun WithdrawSavingDialog(item: AccountItem, wallets: List<AccountItem>, onWithdraw: (WithdrawInput) -> Unit, onDismiss: () -> Unit) {
    val account = item.account
    var amount by remember { mutableStateOf("") }
    var at by remember { mutableStateOf(System.currentTimeMillis()) }
    var wallet by remember { mutableStateOf(wallets.firstOrNull()?.account?.id) }
    var interestOverride by remember { mutableStateOf<String?>(null) }
    val taken = Money.parse(amount)?.coerceAtLeast(0) ?: 0L
    val computed = SavingMaturity.withdrawalInterest(account, taken, at, appZone)
    val interestText = interestOverride ?: computed.takeIf { it > 0 }?.toString().orEmpty()
    val interest = Money.parse(interestText) ?: 0L
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rút: ${account.name}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val due = account.maturityAt?.let { " · đáo hạn ${formatDate(it)}" }.orEmpty()
                Text("Gốc ${Money.format(item.balance)}$due", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                MoneyField(amount, { amount = it }, "Số tiền rút")
                TextButton(onClick = { amount = item.balance.toString() }) { Text("Rút hết") }
                DepositDateButton(at, label = "Ngày rút") { at = it }
                Text("Ví nhận", style = MaterialTheme.typography.labelLarge)
                SourceWalletChips(wallets, wallet ?: NO_SOURCE, allowNone = false) { wallet = it }
                InterestNote(item, taken, at, computed)
                MoneyField(interestText, { interestOverride = it }, "Tiền lãi nhận")
                Summary("Nhận về ví", Money.format(taken + interest), bold = true)
                if (taken in 1 until item.balance) {
                    val rate = account.interestRateBps?.takeIf { it > 0 }?.let { " (giữ ${SavingMaturity.formatRate(it)}%)" }.orEmpty()
                    Summary("Còn lại trong sổ$rate", Money.format(item.balance - taken), bold = false)
                } else if (taken == item.balance && taken > 0) {
                    Text("Rút hết — sổ sẽ ẩn khỏi danh sách, lịch sử giao dịch vẫn giữ.", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = { TextButton(onClick = { onWithdraw(WithdrawInput(amount, interestText, wallet, at)) }) { Text("Rút") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } },
    )
}

@Composable
private fun InterestNote(item: AccountItem, taken: Long, at: Long, computed: Long) {
    val account = item.account
    val text = when {
        account.maturityAt == null || (account.termMonths ?: 0) <= 0 -> "Sổ không kỳ hạn — nhập tiền lãi ngân hàng trả (nếu có)."
        SavingMaturity.isEarly(account, at) -> {
            val days = SavingMaturity.daysHeld(account, at, appZone)
            "Rút trước hạn: lãi ${SavingMaturity.formatRate(SavingMaturity.EARLY_RATE_BPS)}%/năm trên số tiền rút\n" +
                "${Money.format(taken)} × ${SavingMaturity.formatRate(SavingMaturity.EARLY_RATE_BPS)}% × $days ngày / 365 = +${Money.format(computed)}"
        }
        else -> account.interestRateBps?.takeIf { it > 0 }
            ?.let { "Đã đáo hạn: lãi ${SavingMaturity.formatRate(it)}%/năm cả kỳ trên số tiền rút = +${Money.format(computed)}" }
            ?: "Sổ chưa nhập lãi suất — nhập tiền lãi ngân hàng trả."
    }
    Text(text, style = MaterialTheme.typography.bodySmall, color = WarningColor)
}

@Composable
private fun Summary(label: String, value: String, bold: Boolean) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal)
    }
}
