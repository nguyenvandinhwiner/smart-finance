package vn.smartfinance.ui.feature.invest

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.model.Investment
import vn.smartfinance.ui.components.ChoiceChips
import vn.smartfinance.ui.components.MoneyField
import vn.smartfinance.ui.feature.wallet.AccountItem
import vn.smartfinance.ui.feature.wallet.NO_SOURCE

/** Ví nhận tiền hoàn ([walletId] null = chỉ xoá) và số tiền hoàn (chữ, người dùng có thể sửa). */
data class DeleteInput(val walletId: Long?, val refund: String)

/**
 * Xoá khoản đầu tư như xoá một ví: người dùng chọn hoàn tiền về ví nào (mặc định ví đầu tiên, số tiền = giá trị hiện tại)
 * hoặc "Không hoàn tiền" khi khoản này nhập nhầm / đã tất toán ngoài app.
 */
@Composable
fun DeleteInvestmentDialog(
    investment: Investment,
    currentValue: Long,
    wallets: List<AccountItem>,
    onConfirm: (DeleteInput) -> Unit,
    onDismiss: () -> Unit,
) {
    var wallet by remember(investment.id) { mutableLongStateOf(wallets.firstOrNull()?.account?.id ?: NO_SOURCE) }
    var refund by remember(investment.id) { mutableStateOf(currentValue.takeIf { it > 0 }?.toString().orEmpty()) }
    val options = wallets.map { it.account.id to "${it.account.name} · ${Money.compact(it.balance)}" } + (NO_SOURCE to "Không hoàn tiền")
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Xoá ${investment.name}?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Giá trị hiện tại: ${Money.format(currentValue)}", style = MaterialTheme.typography.bodyMedium)
                Text("Hoàn tiền về ví", style = MaterialTheme.typography.labelLarge)
                ChoiceChips(options, wallet) { wallet = it }
                val hint = if (wallet == NO_SOURCE) {
                    "Chỉ xoá khoản này, số dư ví không đổi (khoản nhập nhầm hoặc đã bán ngoài app)."
                } else {
                    MoneyField(refund, { refund = it }, "Số tiền hoàn về ví", placeholder = "vd 12tr5")
                    "Ghi một khoản thu \"Bán Đầu Tư\" vào ví (không tính vào báo cáo thu/chi)."
                }
                Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(DeleteInput(wallet.takeIf { it != NO_SOURCE }, refund)) }) {
                Text("Xoá", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } },
    )
}
