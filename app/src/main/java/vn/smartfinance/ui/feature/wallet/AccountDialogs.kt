package vn.smartfinance.ui.feature.wallet

import android.app.DatePickerDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import vn.smartfinance.core.common.Money
import vn.smartfinance.ui.components.ChoiceChips
import vn.smartfinance.ui.components.MoneyField
import vn.smartfinance.ui.components.appZone
import vn.smartfinance.ui.components.formatDate
import vn.smartfinance.ui.feature.addtx.PickerButton
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/** Lựa chọn "không trừ ví nào" trong các hộp chọn nguồn tiền. */
const val NO_SOURCE = -1L

/** Chip chọn ví nguồn: "Tiền mặt · 1,2tr"; [allowNone] thêm lựa chọn "Không trừ (tiền có sẵn)". */
@Composable
fun SourceWalletChips(wallets: List<AccountItem>, selected: Long, allowNone: Boolean, onSelect: (Long) -> Unit) {
    val options = wallets.map { it.account.id to "${it.account.name} · ${Money.compact(it.balance)}" } +
        (if (allowNone) listOf(NO_SOURCE to "Không trừ (tiền có sẵn)") else emptyList())
    if (options.isEmpty()) {
        Text("Chưa có ví thanh toán nào — hãy thêm ví trước.", color = MaterialTheme.colorScheme.error)
    } else {
        ChoiceChips(options, selected, onSelect)
    }
}

/** Chọn ngày gửi/rút (không cho chọn ngày tương lai); giữ giờ hiện tại để thứ tự giao dịch trong ngày hợp lý. */
@Composable
fun DepositDateButton(timestamp: Long, label: String = "Ngày gửi", onChange: (Long) -> Unit) {
    val context = LocalContext.current
    PickerButton(label, formatDate(timestamp)) {
        val current = Instant.ofEpochMilli(timestamp).atZone(appZone).toLocalDate()
        DatePickerDialog(context, { _, year, month, day ->
            val now = System.currentTimeMillis()
            val picked = LocalDate.of(year, month + 1, day).atTime(LocalTime.now(appZone)).atZone(appZone).toInstant().toEpochMilli()
            onChange(minOf(picked, now))
        }, current.year, current.monthValue - 1, current.dayOfMonth).apply {
            datePicker.maxDate = System.currentTimeMillis()
        }.show()
    }
}

@Composable
fun AddAccountDialog(saving: Boolean, wallets: List<AccountItem>, onAdd: (NewAccountInput) -> Unit, onDismiss: () -> Unit) {
    var input by remember { mutableStateOf(NewAccountInput("", "", "", "", wallets.firstOrNull()?.account?.id)) }
    val number = KeyboardOptions(keyboardType = KeyboardType.Number)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (saving) "Mở sổ tiết kiệm" else "Thêm ví") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(input.name, { input = input.copy(name = it) }, label = { Text("Tên") }, singleLine = true)
                MoneyField(input.initialBalance, { input = input.copy(initialBalance = it) }, if (saving) "Số tiền gửi" else "Số dư đầu")
                if (saving) {
                    DepositDateButton(input.depositAt) { input = input.copy(depositAt = it) }
                    Text("Lấy tiền từ", style = MaterialTheme.typography.labelLarge)
                    SourceWalletChips(wallets, input.fromWalletId ?: NO_SOURCE, allowNone = true) {
                        input = input.copy(fromWalletId = it.takeIf { id -> id != NO_SOURCE })
                    }
                    OutlinedTextField(
                        input.ratePercent, { input = input.copy(ratePercent = it) },
                        label = { Text("Lãi suất %/năm") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                    OutlinedTextField(
                        input.termMonths, { input = input.copy(termMonths = it) },
                        label = { Text("Kỳ hạn (tháng)") }, singleLine = true, keyboardOptions = number,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { onAdd(input) }) { Text(if (saving) "Gửi" else "Thêm") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } },
    )
}

/** Gửi thêm vào sổ tiết kiệm: tiền trừ từ ví chọn. */
@Composable
fun DepositDialog(item: AccountItem, wallets: List<AccountItem>, onConfirm: (Long?, String, Long) -> Unit, onDismiss: () -> Unit) {
    var amount by remember { mutableStateOf("") }
    var at by remember { mutableStateOf(System.currentTimeMillis()) }
    var from by remember { mutableStateOf(wallets.firstOrNull()?.account?.id) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Gửi thêm: ${item.account.name}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MoneyField(amount, { amount = it }, "Số tiền gửi thêm")
                DepositDateButton(at) { at = it }
                Text("Trừ từ ví", style = MaterialTheme.typography.labelLarge)
                SourceWalletChips(wallets, from ?: NO_SOURCE, allowNone = false) { from = it }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(from, amount, at) }) { Text("Gửi") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } },
    )
}

@Composable
fun RenameAccountDialog(item: AccountItem, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(item.account.name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Đổi tên") },
        text = { OutlinedTextField(name, { name = it.take(40) }, label = { Text("Tên mới") }, singleLine = true) },
        confirmButton = { TextButton(onClick = { onConfirm(name) }) { Text("Lưu") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } },
    )
}

/**
 * Xoá ví/sổ. Có giao dịch ⇒ chọn "Chuyển sang ví khác" (mặc định, giữ lịch sử) hoặc "Xoá cả giao dịch".
 * [count] null = đang đếm.
 */
@Composable
fun DeleteAccountDialog(
    item: AccountItem,
    count: Int?,
    targets: List<AccountItem>,
    onConfirm: (moveToId: Long?) -> Unit,
    onDismiss: () -> Unit,
) {
    var moveTo by remember { mutableStateOf(targets.firstOrNull()?.account?.id ?: NO_SOURCE) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Xoá \"${item.account.name}\"?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    count == null -> Text("Đang kiểm tra giao dịch…")
                    count == 0 -> Text("Chưa có giao dịch nào. Xoá xong không khôi phục được.")
                    else -> {
                        Text("Có $count giao dịch. Chọn cách xử lý:")
                        val options = targets.map { it.account.id to "Chuyển giao dịch sang ${it.account.name}" } + (NO_SOURCE to "Xoá cả $count giao dịch")
                        options.forEach { (id, label) -> RadioLine(label, selected = moveTo == id) { moveTo = id } }
                        if (moveTo == NO_SOURCE) {
                            Text(
                                "Giao dịch (kèm ảnh) bị xoá vĩnh viễn; vế còn lại của các lần chuyển khoản vẫn nằm ở ví kia.",
                                color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(moveTo.takeIf { count != 0 && it != NO_SOURCE }) }, enabled = count != null) {
                Text("Xoá", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } },
    )
}

@Composable
private fun RadioLine(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().selectable(selected = selected, onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = null)
        Text(label, Modifier.padding(start = 8.dp))
    }
}
