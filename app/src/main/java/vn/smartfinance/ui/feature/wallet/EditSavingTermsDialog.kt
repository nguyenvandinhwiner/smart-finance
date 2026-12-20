package vn.smartfinance.ui.feature.wallet

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import vn.smartfinance.domain.finance.SavingMaturity
import vn.smartfinance.domain.usecase.UpdateSavingTermsUseCase
import vn.smartfinance.ui.components.appZone
import vn.smartfinance.ui.components.formatDate

/** Nhập ở hộp Sửa lãi suất / kỳ hạn; lãi suất dạng chữ "6,5", kỳ hạn tháng, ngày gửi của kỳ hiện tại. */
data class SavingTermsInput(val ratePercent: String, val termMonths: String, val startAt: Long)

/** Sửa lãi suất, kỳ hạn, ngày gửi của sổ; xem trước ngày đáo hạn mới. Không đổi số dư. */
@Composable
fun EditSavingTermsDialog(item: AccountItem, onConfirm: (SavingTermsInput) -> Unit, onDismiss: () -> Unit) {
    val account = item.account
    var input by remember(account.id) {
        mutableStateOf(
            SavingTermsInput(
                ratePercent = account.interestRateBps?.let(SavingMaturity::formatRate).orEmpty(),
                termMonths = account.termMonths?.toString().orEmpty(),
                startAt = UpdateSavingTermsUseCase.currentStart(account, appZone, fallback = System.currentTimeMillis()),
            ),
        )
    }
    val term = input.termMonths.toIntOrNull()?.takeIf { it > 0 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Lãi suất / kỳ hạn: ${account.name}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    input.ratePercent, { input = input.copy(ratePercent = it) }, label = { Text("Lãi suất %/năm") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                OutlinedTextField(
                    input.termMonths, { input = input.copy(termMonths = it.filter(Char::isDigit).take(3)) },
                    label = { Text("Kỳ hạn (tháng)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                DepositDateButton(input.startAt) { input = input.copy(startAt = it) }
                Text(
                    term?.let { "Đáo hạn mới: ${formatDate(SavingMaturity.nextMaturity(input.startAt, it, appZone))}" }
                        ?: "Không kỳ hạn — sổ sẽ không có ngày đáo hạn.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(input) }) { Text("Lưu") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } },
    )
}
