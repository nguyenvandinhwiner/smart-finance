package vn.smartfinance.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.Transaction
import vn.smartfinance.domain.model.TransactionStatus

/** Một dòng giao dịch: icon danh mục, ghi chú, ví, thẻ đối tượng/sự kiện, số tiền thu/chi. */
@Composable
fun TransactionRow(
    transaction: Transaction,
    category: Category?,
    wallet: Account?,
    hasImages: Boolean = false,
    /** Danh sách không gom theo ngày (vd sắp theo số tiền) ⇒ hiện cả ngày lẫn giờ. */
    showDate: Boolean = false,
    onClick: () -> Unit,
) {
    val categoryName = category?.name ?: "Không rõ danh mục"
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryBadge(category?.icon, categoryName, category?.color)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                transaction.note?.takeIf(String::isNotBlank) ?: categoryName,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOfNotNull(
                    categoryName.takeIf { !transaction.note.isNullOrBlank() },
                    wallet?.name,
                    if (showDate) formatDateTime(transaction.timestamp) else formatTime(transaction.timestamp),
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            TagRow(transaction, hasImages)
        }
        Spacer(Modifier.width(8.dp))
        AmountText(transaction.amount)
    }
}

@Composable
private fun TagRow(transaction: Transaction, hasImages: Boolean) {
    val tags = buildList {
        if (hasImages) add("📎 Ảnh" to Color(0xFF16A085))
        transaction.personName?.takeIf(String::isNotBlank)?.let { add("👤 $it" to Color(0xFF4A90E2)) }
        transaction.event?.takeIf(String::isNotBlank)?.let { add("📌 $it" to Color(0xFF9B59B6)) }
        if (transaction.status == TransactionStatus.PENDING_NOTE) add("Chờ ghi chú" to Color(0xFFF5A623))
        if (transaction.excludeFromReport) add("Ngoài báo cáo" to Color(0xFF7F8C8D))
    }
    if (tags.isEmpty()) return
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        tags.forEach { (text, color) -> Tag(text, color) }
    }
}

@Composable
fun Tag(text: String, color: Color) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        maxLines = 1,
        modifier = Modifier
            .background(color.copy(alpha = 0.15f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}
