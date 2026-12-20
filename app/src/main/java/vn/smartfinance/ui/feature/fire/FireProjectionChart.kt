package vn.smartfinance.ui.feature.fire

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import vn.smartfinance.core.common.Money
import vn.smartfinance.ui.components.appZone
import java.time.LocalDate

val STANDARD_COLOR = Color(0xFF22D3EE)
val LEAN_COLOR = Color(0xFFA855F7)
private val LINE_START = Color(0xFF6366F1)
private val REACHED_FILL = Color(0xFF14C45A)

/**
 * Vốn dự phóng theo năm (đường chuyển màu tím → xanh), hai mức Lean / Chuẩn nét đứt, nhãn ở năm đầu,
 * khoảng 1/3, mốc đạt Tự do (★) và năm cuối; phần sau mốc đạt tô xanh lá. Canvas tự vẽ (D33).
 */
@Composable
fun FireProjectionChart(values: List<Long>, startYear: Int, standard: Long, lean: Long, reachMonths: Int?) {
    val measurer = rememberTextMeasurer()
    val onSurface = MaterialTheme.colorScheme.onSurface
    val axis = MaterialTheme.colorScheme.onSurfaceVariant
    val maxValue = (values + standard).max().coerceAtLeast(1) * HEADROOM
    val lastIndex = (values.size - 1).coerceAtLeast(1)
    val reachYear = reachMonths?.let { it / 12f }?.takeIf { it <= lastIndex }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(Modifier.fillMaxWidth().height(230.dp)) {
            val top = 28.dp.toPx()
            fun x(i: Float) = size.width * i / lastIndex
            fun y(v: Long) = top + (size.height - top) * (1 - (v / maxValue).toFloat().coerceIn(0f, 1f))
            val line = Path().apply { values.forEachIndexed { i, v -> if (i == 0) moveTo(x(0f), y(v)) else lineTo(x(i.toFloat()), y(v)) } }
            val area = Path().apply { addPath(line); lineTo(x(lastIndex.toFloat()), size.height); lineTo(0f, size.height); close() }
            drawPath(area, Brush.verticalGradient(listOf(LINE_START.copy(alpha = 0.35f), Color.Transparent)))
            reachYear?.let { r ->
                clipRect(left = x(r)) { drawPath(area, Brush.verticalGradient(listOf(REACHED_FILL.copy(alpha = 0.45f), REACHED_FILL.copy(alpha = 0.05f)))) }
            }
            dashed(y(lean), LEAN_COLOR)
            dashed(y(standard), STANDARD_COLOR)
            drawLabel(measurer, "Mục tiêu Tự do Tiêu chuẩn (${Money.compact(standard)})", Offset(0f, y(standard)), STANDARD_COLOR, above = true)
            drawLabel(measurer, "Lean FIRE (${Money.compact(lean)})", Offset(0f, y(lean)), LEAN_COLOR, above = false)
            drawPath(line, Brush.horizontalGradient(listOf(LINE_START, STANDARD_COLOR, REACHED_FILL)), style = Stroke(3.dp.toPx()))
            pointLabels(values, reachYear).forEach { (i, text) ->
                val value = if (i == reachYear) standard else values[i.toInt()]
                val point = Offset(x(i), y(value))
                drawCircle(if (i == reachYear) STANDARD_COLOR else LINE_START, 5.dp.toPx(), point)
                drawLabel(measurer, text(startYear), point, onSurface, above = true, centered = true)
            }
        }
        YearAxis(startYear, lastIndex, axis)
        Legend(standard, lean)
    }
}

/** Các điểm có nhãn: năm đầu, ~1/3 quãng, mốc đạt Tự do (★), năm cuối. */
private fun pointLabels(values: List<Long>, reachYear: Float?): List<Pair<Float, (Int) -> String>> {
    val last = values.lastIndex
    val list = mutableListOf<Pair<Float, (Int) -> String>>(0f to { y -> "$y: ${Money.compact(values[0])}" })
    val third = last / 3
    if (third > 0 && (reachYear == null || reachYear - third > 1.5f)) list += third.toFloat() to { y -> "${y + third}: ${Money.compact(values[third])}" }
    // Năm đạt tính như dòng "Dự kiến đạt mốc": hôm nay + số tháng (không làm tròn theo trục năm).
    reachYear?.takeIf { it > 0f }?.let { r ->
        list += r to { _ -> "${LocalDate.now(appZone).plusMonths(Math.round(r * 12).toLong()).year} (Đạt FI) ★" }
    }
    if (last > 0 && (reachYear == null || last - reachYear > 1.5f)) list += last.toFloat() to { y -> "${y + last}: ${Money.compact(values[last])}" }
    return list
}

private fun DrawScope.dashed(y: Float, color: Color) =
    drawLine(color, Offset(0f, y), Offset(size.width, y), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f)))

private fun DrawScope.drawLabel(measurer: TextMeasurer, text: String, at: Offset, color: Color, above: Boolean, centered: Boolean = false) {
    val layout = measurer.measure(text, TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = color))
    val gap = 6.dp.toPx()
    val left = if (centered) (at.x - layout.size.width / 2).coerceIn(0f, size.width - layout.size.width) else at.x
    val top = if (above) at.y - layout.size.height - gap else at.y + gap / 2
    drawText(layout, topLeft = Offset(left, top.coerceIn(0f, size.height - layout.size.height)))
}

@Composable
private fun YearAxis(startYear: Int, years: Int, color: Color) {
    val step = ((years + 6) / 7).coerceAtLeast(1)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        (0..years step step).forEach { Text("${startYear + it}", style = MaterialTheme.typography.labelSmall, color = color) }
    }
}

@Composable
private fun Legend(standard: Long, lean: Long) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally)) {
        LegendItem(LINE_START, "Tài sản tích luỹ")
        LegendItem(LEAN_COLOR, "Lean (${Money.compact(lean)})")
        LegendItem(STANDARD_COLOR, "Chuẩn (${Money.compact(standard)})")
    }
}

@Composable
private fun LegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(color, MaterialTheme.shapes.extraSmall))
        Box(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

private const val HEADROOM = 1.08
