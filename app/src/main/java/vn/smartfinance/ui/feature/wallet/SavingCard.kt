package vn.smartfinance.ui.feature.wallet

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.finance.SavingMaturity
import vn.smartfinance.ui.components.appZone
import vn.smartfinance.ui.components.formatDate
import vn.smartfinance.ui.theme.IncomeColor
import vn.smartfinance.ui.theme.WarningColor

/** Thẻ một sổ tiết kiệm: tên (lãi suất) · kỳ hạn/đáo hạn · gốc bên trái, lãi bên phải · nút Rút và Tùy chọn. */
@Composable
fun SavingCard(item: AccountItem, matured: Boolean, now: Long, onWithdraw: () -> Unit, onOptions: () -> Unit) {
    val account = item.account
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        border = if (matured) BorderStroke(1.dp, WarningColor) else null,
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(account.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f, fill = false))
                Text(" (${rateLabel(account.interestRateBps)})", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            termLine(item, matured)?.let { (text, warn) ->
                Text(
                    text, style = MaterialTheme.typography.bodySmall,
                    color = if (warn) WarningColor else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Label("Tiền gốc")
                    Text(Money.format(item.balance), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                }
                InterestColumn(item, matured, now)
            }
            HorizontalDivider(Modifier.padding(vertical = 10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onWithdraw, modifier = Modifier.weight(1f)) { Text("Rút") }
                OutlinedButton(onClick = onOptions, modifier = Modifier.weight(1f)) { Text("Tùy chọn") }
            }
        }
    }
}

@Composable
private fun InterestColumn(item: AccountItem, matured: Boolean, now: Long) {
    val preview = SavingMaturity.interestPreview(item.account, item.balance, now, appZone)
    Column(horizontalAlignment = Alignment.End) {
        Label(if (matured) "Lãi cả kỳ" else "Lãi đến nay")
        val value = preview?.let { if (matured) it.atMaturity else it.accrued }
        Text(
            value?.let { "+${Money.format(it)}" } ?: "—",
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
            color = if (value != null) IncomeColor else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Label(text: String) =
    Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

private fun rateLabel(bps: Int?): String = bps?.takeIf { it > 0 }?.let { "${SavingMaturity.formatRate(it)}%/năm" } ?: "chưa nhập lãi suất"

/** Dòng kỳ hạn/đáo hạn; second = true khi cần tô màu cảnh báo (đã đáo hạn). */
private fun termLine(item: AccountItem, matured: Boolean): Pair<String, Boolean>? {
    val account = item.account
    val maturity = account.maturityAt
    if (matured && maturity != null) return "Đã đáo hạn ${formatDate(maturity)}" to true
    val parts = listOfNotNull(account.termMonths?.let { "Kỳ hạn $it tháng" }, maturity?.let { "đáo hạn ${formatDate(it)}" })
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")?.replaceFirstChar { it.uppercase() }?.let { it to false }
}
