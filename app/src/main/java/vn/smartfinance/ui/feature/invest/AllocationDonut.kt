package vn.smartfinance.ui.feature.invest

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.finance.AllocationGroup
import vn.smartfinance.domain.finance.AllocationSlice

/** Màu cố định theo nhóm để người dùng nhận ra ngay giữa các lần mở. */
fun AllocationGroup.color(): Color = when (this) {
    AllocationGroup.WALLETS -> Color(0xFF2BB673)
    AllocationGroup.SAVINGS -> Color(0xFF4C9AFF)
    AllocationGroup.RECEIVABLES -> Color(0xFF9B8AFB)
    AllocationGroup.STOCK -> Color(0xFFFF8A4C)
    AllocationGroup.GOLD -> Color(0xFFF5C542)
    AllocationGroup.CRYPTO -> Color(0xFF00B8A9)
}

/** Biểu đồ vành khuyên phân bổ tài sản + chú thích tỷ trọng (Canvas, D33). */
@Composable
fun AllocationDonut(slices: List<AllocationSlice>) {
    val total = slices.sumOf { it.value }.toDouble()
    if (total <= 0) {
        Text("Chưa có tài sản dương để phân bổ.", style = MaterialTheme.typography.bodyMedium)
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(140.dp)) {
            val stroke = 26.dp.toPx()
            var start = -90f
            slices.forEach { slice ->
                val sweep = (slice.value / total * 360).toFloat()
                drawArc(slice.group.color(), start, sweep - GAP_DEGREES.coerceAtMost(sweep), useCenter = false,
                    topLeft = androidx.compose.ui.geometry.Offset(stroke / 2, stroke / 2),
                    size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke), style = Stroke(stroke))
                start += sweep
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            slices.forEach { slice -> LegendRow(slice, slice.value / total * 100) }
        }
    }
}

@Composable
private fun LegendRow(slice: AllocationSlice, percent: Double) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(slice.group.color(), CircleShape))
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(slice.group.label, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
            Text(Money.compact(slice.value), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(Money.percent(percent), style = MaterialTheme.typography.labelLarge)
    }
}

private const val GAP_DEGREES = 1.5f
