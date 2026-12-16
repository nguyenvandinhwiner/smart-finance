package vn.smartfinance.ui.feature.report

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.finance.NetWorthPoint
import kotlin.math.roundToInt

/** Đường cong Tài Sản Ròng cuối mỗi kỳ, nền chuyển sắc; chạm để xem giá trị một kỳ. */
@Composable
fun NetWorthLineChart(points: List<NetWorthPoint>) {
    var selected by remember(points) { mutableIntStateOf(points.lastIndex) }
    val line = MaterialTheme.colorScheme.primary
    val guide = MaterialTheme.colorScheme.outlineVariant
    val min = points.minOf { it.value }
    val max = points.maxOf { it.value }
    val span = (max - min).coerceAtLeast(1).toFloat()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        points.getOrNull(selected)?.let {
            Text("${it.label}: ${Money.format(it.value)}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        Canvas(Modifier.fillMaxWidth().height(180.dp).pointerInput(points.size) {
            detectTapGestures { tap ->
                selected = if (points.size < 2) 0 else (tap.x / size.width * points.lastIndex).roundToInt().coerceIn(0, points.lastIndex)
            }
        }) {
            val pad = 6.dp.toPx()
            val h = size.height - 2 * pad
            fun x(i: Int) = if (points.size < 2) size.width / 2 else size.width * i / points.lastIndex
            fun y(v: Long) = pad + h * (1f - (v - min) / span)
            val path = Path().apply {
                points.forEachIndexed { i, p -> if (i == 0) moveTo(x(i), y(p.value)) else lineTo(x(i), y(p.value)) }
            }
            val area = Path().apply {
                addPath(path)
                lineTo(x(points.lastIndex), size.height)
                lineTo(x(0), size.height)
                close()
            }
            drawPath(area, Brush.verticalGradient(listOf(line.copy(alpha = 0.35f), line.copy(alpha = 0f))))
            drawPath(path, line, style = Stroke(width = 2.5.dp.toPx()))
            if (min < 0 && max > 0) drawLine(guide, Offset(0f, y(0)), Offset(size.width, y(0)), strokeWidth = 1.dp.toPx())
            points.getOrNull(selected)?.let { p ->
                drawLine(guide, Offset(x(selected), 0f), Offset(x(selected), size.height), strokeWidth = 1.dp.toPx())
                drawCircle(line, radius = 5.dp.toPx(), center = Offset(x(selected), y(p.value)))
            }
        }
        val labels = when {
            points.size <= 2 -> points.map { it.label }
            else -> listOf(points.first().label, points[points.size / 2].label, points.last().label)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            labels.forEach { Text(it, style = MaterialTheme.typography.labelSmall) }
        }
        Text(
            "Thấp nhất ${Money.compact(min)} · Cao nhất ${Money.compact(max)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
