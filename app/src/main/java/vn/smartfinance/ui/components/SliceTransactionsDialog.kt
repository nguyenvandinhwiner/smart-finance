package vn.smartfinance.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.Transaction

/** Giao dịch tạo nên một lát biểu đồ tròn (chạm vào lát hoặc dòng chú thích để mở). */
data class SliceDetail(
    val title: String,
    val period: String,
    val total: Long,
    val transactions: List<Transaction>,
    val categories: Map<Long, Category>,
    val accounts: Map<Long, Account>,
    /** Dấu trước tổng tiền: "−" cho lát chi, "+" cho lát thu. */
    val sign: String = "−",
)

/** Hộp danh sách giao dịch của một lát; chạm một dòng để mở sửa giao dịch đó. */
@Composable
fun SliceTransactionsDialog(detail: SliceDetail, onEdit: (Long) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(detail.title) },
        text = {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 460.dp)) {
                item {
                    Text(
                        "${detail.period} · ${detail.transactions.size} giao dịch · ${detail.sign}${Money.format(detail.total)}",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (detail.transactions.isEmpty()) item { Text("Không có giao dịch.") }
                items(detail.transactions, key = { it.id }) { tx ->
                    TransactionRow(tx, detail.categories[tx.categoryId], detail.accounts[tx.walletId]) { onDismiss(); onEdit(tx.id) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Đóng") } },
    )
}
