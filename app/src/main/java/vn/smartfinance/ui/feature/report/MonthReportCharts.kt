package vn.smartfinance.ui.feature.report

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.finance.CategoryShare
import vn.smartfinance.domain.finance.LabelTotal
import vn.smartfinance.domain.finance.MonthReport
import vn.smartfinance.ui.components.CategoryBadge
import vn.smartfinance.ui.components.parseHexColor
import vn.smartfinance.ui.theme.ExpenseColor
import vn.smartfinance.ui.theme.IncomeColor

private val WEEKDAY_LABELS = listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN")
private val TRACK_SHAPE = RoundedCornerShape(3.dp)

/** Tổng kết tháng: đã chi, thu, còn lại, tỉ lệ để dành, so với tháng trước. */
@Composable
fun MonthSummary(report: MonthReport) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column {
            Text("Đã chi", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(Money.format(report.expense), style = MaterialTheme.typography.headlineMedium, color = ExpenseColor)
            Text(changeText(report), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Stat("Thu", Money.compact(report.income), IncomeColor, Modifier.weight(1f))
            Stat("Còn lại", Money.compact(report.net), if (report.net >= 0) IncomeColor else ExpenseColor, Modifier.weight(1f))
            Stat("Để dành", report.savingsRate?.let(Money::percent) ?: "—", MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
        }
        if (report.daysElapsed > 0) {
            Text(
                "Trung bình ${Money.format(report.averageDailyExpense)} mỗi ngày trong ${report.daysElapsed} ngày",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun changeText(report: MonthReport): String {
    val previous = report.month.minusMonths(1)
    val basis = if (report.previousSamePeriodExpense != null) {
        "cùng kỳ tháng trước (1–${minOf(report.daysElapsed, previous.lengthOfMonth())}/${previous.monthValue}: ${Money.compact(report.comparedExpense)})"
    } else {
        "tháng trước (${Money.compact(report.previousExpense)})"
    }
    val change = report.expenseChangePercent
    val head = when {
        change == null -> "Chưa có chi tiêu ${basis.substringBefore(" (")} để so sánh"
        change > 0 -> "Nhiều hơn $change% so với $basis"
        change < 0 -> "Ít hơn ${-change}% so với $basis"
        else -> "Bằng $basis"
    }
    return if (report.previousSamePeriodExpense != null) "$head · cả tháng ${previous.monthValue}: ${Money.compact(report.previousExpense)}" else head
}

@Composable
private fun Stat(label: String, value: String, color: Color, modifier: Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium, color = color, maxLines = 1)
    }
}

/** Cơ cấu theo nhóm danh mục: thanh tỉ trọng màu danh mục, kèm thay đổi so với tháng trước ([samePeriod]: cùng kỳ). */
@Composable
fun CategoryShareList(shares: List<CategoryShare>, samePeriod: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        shares.forEach { share ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                CategoryBadge(share.category.icon, share.category.name, share.category.color, size = 32.dp)
                Column(Modifier.weight(1f).padding(start = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row {
                        Text(share.category.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f),
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(Money.compact(share.amount), style = MaterialTheme.typography.titleSmall)
                    }
                    ShareTrack((share.percent / 100).toFloat(), parseHexColor(share.category.color, MaterialTheme.colorScheme.primary))
                    Text(shareCaption(share, samePeriod), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

private fun shareCaption(share: CategoryShare, samePeriod: Boolean): String {
    val part = Money.percent(share.percent)
    val diff = share.amount - share.previous
    val ref = if (samePeriod) "cùng kỳ tháng trước" else "tháng trước"
    return when {
        share.previous == 0L -> "$part, $ref không có"
        diff > 0 -> "$part, tăng ${Money.compact(diff)} so với $ref"
        diff < 0 -> "$part, giảm ${Money.compact(-diff)} so với $ref"
        else -> "$part, như $ref"
    }
}

@Composable
private fun ShareTrack(fraction: Float, color: Color) {
    Box(Modifier.fillMaxWidth().height(6.dp).clip(TRACK_SHAPE).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0.01f, 1f)).height(6.dp).clip(TRACK_SHAPE).background(color))
    }
}

/** Danh sách tổng theo ví / sự kiện: tên, số khoản, số tiền và thanh so với mục lớn nhất. */
@Composable
fun LabelTotalList(items: List<LabelTotal>, nameOf: (LabelTotal) -> String) {
    val max = items.maxOfOrNull { it.amount }?.coerceAtLeast(1) ?: 1
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items.forEach { item ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row {
                    Text(nameOf(item), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f),
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${item.count} khoản  ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(Money.compact(item.amount), style = MaterialTheme.typography.titleSmall)
                }
                ShareTrack(item.amount.toFloat() / max, MaterialTheme.colorScheme.primary)
            }
        }
    }
}

/** Chi theo thứ trong tuần; thứ chi nhiều nhất tô màu chi, còn lại màu trung tính. */
@Composable
fun WeekdayBars(values: List<Long>) {
    val max = values.maxOrNull()?.coerceAtLeast(1) ?: 1
    val peak = values.indexOf(values.maxOrNull())
    val muted = MaterialTheme.colorScheme.surfaceContainerHigh
    val peakColor = ExpenseColor
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(Modifier.fillMaxWidth().height(120.dp)) {
            val slot = size.width / values.size
            val bar = slot * 0.5f
            values.forEachIndexed { i, v ->
                val h = size.height * v / max
                drawRoundRect(
                    color = if (i == peak && v > 0) peakColor else muted,
                    topLeft = Offset(i * slot + (slot - bar) / 2, size.height - h),
                    size = Size(bar, h),
                    cornerRadius = CornerRadius(4.dp.toPx()),
                )
            }
        }
        Row {
            WEEKDAY_LABELS.forEach {
                Text(it, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (peak >= 0 && values[peak] > 0) {
            Text(
                "Bạn chi nhiều nhất vào ${weekdayName(peak)}: ${Money.compact(values[peak])} trong tháng",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun weekdayName(index: Int): String = if (index == 6) "Chủ Nhật" else "Thứ ${listOf("Hai", "Ba", "Tư", "Năm", "Sáu", "Bảy")[index]}"
