package vn.smartfinance.ui.feature.networth

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.finance.WalletSeries
import vn.smartfinance.domain.model.Account
import java.time.LocalDate

private val SERIES_COLORS = listOf(
    Color(0xFF22C979), Color(0xFF3B82F6), Color(0xFFF5B014), Color(0xFFE5485F),
    Color(0xFF7C5CFA), Color(0xFF14B8C4), Color(0xFFF97316), Color(0xFFEC4899),
)

fun seriesColor(index: Int): Color = SERIES_COLORS[index % SERIES_COLORS.size]

/** Hàng chip: "Tổng tài sản" (mặc định) hoặc chọn nhiều ví để so sánh số dư. */
@Composable
fun WalletPicker(wallets: List<Account>, selected: Set<Long>, onTotal: () -> Unit, onToggle: (Long) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = selected.isEmpty(), onClick = onTotal, label = { Text("Tổng tài sản") })
        wallets.forEach { w -> FilterChip(selected = w.id in selected, onClick = { onToggle(w.id) }, label = { Text(w.name, maxLines = 1) }) }
    }
}

/** Mỗi ví đã chọn là một đường số dư qua các mốc cuối tháng; chú thích ghi số dư hiện tại. */
@Composable
fun WalletLineChart(series: List<WalletSeries>, ends: List<LocalDate>) {
    val grid = MaterialTheme.colorScheme.outlineVariant
    val all = series.flatMap { it.values }
    val maxValue = (all.maxOrNull() ?: 0L).coerceAtLeast(1L) * HEADROOM
    val minValue = (all.minOrNull() ?: 0L).coerceAtMost(0L).toDouble()
    val last = (ends.size - 1).coerceAtLeast(1)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(Modifier.fillMaxWidth().height(220.dp)) {
            val top = 12.dp.toPx()
            fun x(i: Int) = size.width * i / last
            fun y(v: Long) = top + (size.height - top) * (1 - ((v - minValue) / (maxValue - minValue)).toFloat().coerceIn(0f, 1f))
            repeat(GRID_LINES + 1) { g ->
                val yy = top + (size.height - top) * g / GRID_LINES
                drawLine(grid, Offset(0f, yy), Offset(size.width, yy), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
            }
            series.forEachIndexed { s, ws ->
                val path = Path().apply { ws.values.forEachIndexed { i, v -> if (i == 0) moveTo(x(i), y(v)) else lineTo(x(i), y(v)) } }
                drawPath(path, seriesColor(s), style = Stroke(2.5.dp.toPx()))
                ws.values.lastOrNull()?.let { drawCircle(seriesColor(s), 4.dp.toPx(), Offset(x(ws.values.lastIndex), y(it))) }
            }
        }
        if (ends.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf(ends.first(), ends.last()).distinct().forEach {
                    Text("${it.monthValue}/${it.year}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        series.forEachIndexed { s, ws ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).background(seriesColor(s), CircleShape))
                Text("  ${ws.name}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1)
                Text(Money.compact(ws.values.lastOrNull() ?: 0), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold))
            }
        }
    }
}

private const val HEADROOM = 1.1
private const val GRID_LINES = 4
