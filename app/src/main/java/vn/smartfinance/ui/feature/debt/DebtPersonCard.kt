package vn.smartfinance.ui.feature.debt

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.CallMade
import androidx.compose.material.icons.automirrored.outlined.CallReceived
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.finance.DebtLoan
import vn.smartfinance.domain.finance.PersonDebt
import vn.smartfinance.ui.components.formatDate
import vn.smartfinance.ui.components.initials
import vn.smartfinance.ui.components.label
import vn.smartfinance.ui.theme.ExpenseColor
import vn.smartfinance.ui.theme.IncomeColor

@Composable
private fun OutlinedCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(
        modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) { content() }
}

/** Thẻ tổng: Đang cho vay | Đang nợ, kèm số đối tượng còn mở. */
@Composable
fun DebtSummaryCard(state: DebtBookUiState) {
    val lenders = state.people.count { it.outstanding > 0 }
    val creditors = state.people.count { it.outstanding < 0 }
    OutlinedCard {
        Row(Modifier.height(IntrinsicSize.Min).padding(vertical = 20.dp)) {
            SummaryHalf(
                Icons.AutoMirrored.Outlined.CallMade, "Đang cho vay", state.summary.receivable, IncomeColor,
                if (lenders > 0) "$lenders đối tượng chưa thu" else "Không có khoản cho vay", Modifier.weight(1f),
            )
            VerticalDivider(Modifier.fillMaxHeight(), color = MaterialTheme.colorScheme.outlineVariant)
            SummaryHalf(
                Icons.AutoMirrored.Outlined.CallReceived, "Đang nợ", state.summary.payable, ExpenseColor,
                if (creditors > 0) "$creditors đối tượng chưa trả" else "Không có khoản nợ", Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SummaryHalf(icon: ImageVector, title: String, amount: Long, color: Color, caption: String, modifier: Modifier) {
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, contentDescription = null, tint = dim, modifier = Modifier.size(20.dp))
            Text(title, style = MaterialTheme.typography.bodyLarge)
        }
        Text(
            Money.format(amount), color = if (amount > 0) color else dim, maxLines = 1,
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black),
        )
        Text(caption, style = MaterialTheme.typography.bodyMedium, color = dim)
    }
}

/** Thẻ một đối tượng: còn phải thu/trả, ghi chú gần nhất, nút Lịch sử và Ghi nhận trả nợ. */
@Composable
fun PersonDebtCard(
    person: PersonDebt,
    expanded: Boolean,
    categoryNames: Map<Long, String>,
    onToggle: () -> Unit,
    onRepayPerson: () -> Unit,
    onRepay: (DebtLoan) -> Unit,
    onLendMore: () -> Unit,
    onAdjust: () -> Unit,
    onDelete: () -> Unit,
    onEdit: (Long) -> Unit,
) {
    val settled = person.outstanding == 0L
    OutlinedCard {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PersonAvatar(person.displayName, settled)
                Text(
                    person.displayName, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                if (settled) SettledBadge()
            }
            OutstandingLine(person.outstanding)
            LatestNote(person, categoryNames)
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilledTonalButton(onClick = onToggle, shape = MaterialTheme.shapes.small) {
                    Icon(Icons.Outlined.History, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(if (expanded) "  Thu gọn" else "  Lịch sử")
                }
                Box(Modifier.weight(1f))
                if (!settled) {
                    Button(onClick = onRepayPerson, shape = MaterialTheme.shapes.small) { Text("Ghi nhận trả nợ", fontWeight = FontWeight.Bold) }
                }
            }
            if (expanded) {
                person.loans.forEach { loan -> LoanBlock(loan, categoryNames, onRepay = { onRepay(loan) }, onEdit = onEdit) }
                TextButton(onClick = onLendMore) { Text("+ Thêm khoản mới với ${person.displayName}") }
                TextButton(onClick = onAdjust) { Text("Hiệu chỉnh số còn lại") }
                TextButton(onClick = onDelete) { Text("Xoá ${person.displayName} khỏi Sổ Nợ", color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}

@Composable
private fun OutstandingLine(outstanding: Long) {
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    val text = buildAnnotatedString {
        when {
            outstanding > 0 -> { append("Còn phải thu: "); withStyle(SpanStyle(color = IncomeColor, fontWeight = FontWeight.Bold)) { append(Money.format(outstanding)) } }
            outstanding < 0 -> { append("Còn phải trả: "); withStyle(SpanStyle(color = ExpenseColor, fontWeight = FontWeight.Bold)) { append(Money.format(-outstanding)) } }
            else -> withStyle(SpanStyle(color = dim)) { append("Đã tất toán • "); withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(Money.format(0)) } }
        }
    }
    Text(text, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Normal))
}

/** Ghi chú (hoặc tên danh mục) và ngày của giao dịch gần nhất. */
@Composable
private fun LatestNote(person: PersonDebt, categoryNames: Map<Long, String>) {
    val entry = person.loans.flatMap { it.entries }.maxByOrNull { it.transaction.timestamp } ?: return
    val tx = entry.transaction
    val what = tx.note?.takeIf(String::isNotBlank) ?: categoryNames[tx.categoryId] ?: entry.kind.label()
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Outlined.Description, contentDescription = null, tint = dim, modifier = Modifier.size(18.dp))
        Text("$what • ${formatDate(tx.timestamp)}", color = dim, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SettledBadge() {
    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Text(
            "Đã tất toán", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

/** Ảnh đại diện: khiên khi đã tất toán, toà nhà với đơn vị/tổ chức, còn lại là chữ cái đầu. */
@Composable
private fun PersonAvatar(name: String, settled: Boolean) {
    val icon = when {
        settled -> Icons.Outlined.VerifiedUser
        isOrganization(name) -> Icons.Outlined.Business
        else -> null
    }
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.size(44.dp)) {
        Box(contentAlignment = Alignment.Center) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(24.dp))
            } else {
                Text(initials(name), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private val ORG_WORDS = listOf("phòng", "ban", "công ty", "cty", "nhóm", "team", "hội", "tổ", "đội", "xưởng", "cửa hàng", "shop")

internal fun isOrganization(name: String): Boolean {
    val lower = name.trim().lowercase()
    return ORG_WORDS.any { lower == it || lower.startsWith("$it ") }
}
