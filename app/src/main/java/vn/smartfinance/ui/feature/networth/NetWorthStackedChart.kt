package vn.smartfinance.ui.feature.networth

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.finance.NetWorthLayers
import java.time.LocalDate

val WALLET_COLOR = Color(0xFF22C979)
val SAVING_COLOR = Color(0xFF3B82F6)
val DEBT_COLOR = Color(0xFF7C5CFA)
val INVEST_COLOR = Color(0xFFF5B014)
private val TOTAL_COLOR = Color(0xFF34E39A)

/** Miền chồng Ví / Tiết kiệm / Đầu tư / Cho vay (phần dương) + đường tổng có nhãn tại tháng 12 mỗi năm và tháng cuối. */
@Composable
fun NetWorthStackedChart(points: List<NetWorthLayers>) {
    val measurer = rememberTextMeasurer()
    val label = MaterialTheme.colorScheme.onSurface
    val grid = MaterialTheme.colorScheme.outlineVariant
    val layers = points.map { listOf(it.wallets, it.savings, it.investments, it.debt).map { v -> v.coerceAtLeast(0) } }
    val maxValue = (layers.map { it.sum() } + points.map { it.total }).max().coerceAtLeast(1) * HEADROOM
    val last = (points.size - 1).coerceAtLeast(1)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(Modifier.fillMaxWidth().height(240.dp)) {
            val top = 34.dp.toPx()
            fun x(i: Int) = size.width * i / last
            fun y(v: Long) = top + (size.height - top) * (1 - (v / maxValue).toFloat().coerceIn(0f, 1f))
            repeat(GRID_LINES + 1) { g ->
                val yy = top + (size.height - top) * g / GRID_LINES
                drawLine(grid, Offset(0f, yy), Offset(size.width, yy), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
            }
            // Vẽ từ lớp trên cùng (tổng 4 lớp) xuống lớp đáy để lớp dưới phủ lên.
            listOf(DEBT_COLOR to 4, INVEST_COLOR to 3, SAVING_COLOR to 2, WALLET_COLOR to 1).forEach { (color, depth) ->
                val path = Path().apply {
                    moveTo(0f, size.height)
                    layers.forEachIndexed { i, l -> lineTo(x(i), y(l.take(depth).sum())) }
                    lineTo(x(points.lastIndex), size.height)
                    close()
                }
                drawPath(path, color.copy(alpha = 0.55f))
            }
            val line = Path().apply { points.forEachIndexed { i, p -> if (i == 0) moveTo(x(i), y(p.total)) else lineTo(x(i), y(p.total)) } }
            drawPath(line, TOTAL_COLOR, style = Stroke(3.dp.toPx()))
            labelIndexes(points).forEach { i ->
                val at = Offset(x(i), y(points[i].total))
                drawCircle(TOTAL_COLOR, 5.dp.toPx(), at)
                drawPointLabel(measurer, "${monthText(points[i].end)}: ${Money.compact(points[i].total)}", at, label)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            axisIndexes(points.size).forEach {
                Text(monthText(points[it].end), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Tháng 12 các năm (tối đa 3 năm gần nhất) và điểm cuối. */
private fun labelIndexes(points: List<NetWorthLayers>): List<Int> {
    val decembers = points.indices.filter { points[it].end.monthValue == 12 && it != points.lastIndex }.takeLast(MAX_LABELS - 1)
    return (decembers + points.lastIndex).filter { it >= 0 }.distinct()
}

private fun axisIndexes(count: Int): List<Int> =
    if (count <= 1) listOf(0) else (0 until AXIS_LABELS).map { it * (count - 1) / (AXIS_LABELS - 1) }.distinct()

private fun monthText(date: LocalDate) = "${date.monthValue}/${date.year}"

private fun DrawScope.drawPointLabel(measurer: TextMeasurer, text: String, at: Offset, color: Color) {
    val layout = measurer.measure(text, TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, color = color))
    val left = (at.x - layout.size.width / 2).coerceIn(0f, size.width - layout.size.width)
    val top = (at.y - layout.size.height - 8.dp.toPx()).coerceAtLeast(0f)
    drawText(layout, topLeft = Offset(left, top))
}

private const val HEADROOM = 1.12
private const val GRID_LINES = 4
private const val MAX_LABELS = 4
private const val AXIS_LABELS = 5
