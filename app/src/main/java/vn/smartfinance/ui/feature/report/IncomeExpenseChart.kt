package vn.smartfinance.ui.feature.report

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.finance.FlowPoint
import vn.smartfinance.domain.finance.FlowTimeline
import vn.smartfinance.ui.components.ChartAxis
import vn.smartfinance.ui.theme.ExpenseColor
import vn.smartfinance.ui.theme.IncomeColor

enum class ChartStyle { BAR, LINE }

private val PLOT_HEIGHT = 170.dp
private val LABEL_HEIGHT = 18.dp
private val GUTTER_GAP = 6.dp
private const val MAX_AXIS_LABELS = 8
private const val MAX_DOT_POINTS = 16
private const val FULL_RATE = 100.0
private val RATE_TICKS = listOf(0, 50, 100)
private val SavingColor = Color(0xFFF5B014)

/** Kích thước vùng vẽ: trục tung tiền bên trái, trục % tiết kiệm bên phải, nhãn mốc bên dưới. */
private class Frame(val left: Float, val width: Float, val height: Float, count: Int) {
    val slot = width / count
    fun y(fraction: Float) = height - height * fraction.coerceIn(0f, 1f)
}

/**
 * Thu (xanh) – Chi (đỏ) theo mốc thời gian, dạng cột đôi hoặc hai đường, trục tung chia vạch tròn số;
 * đường vàng = tỷ lệ tiết kiệm (trục % bên phải, chi vượt thu ghi ở 0% bằng chấm đỏ). Chạm một mốc để xem số liệu;
 * nhiều mốc (vd 31 ngày) thì trục ngang chỉ ghi cách quãng để chữ không chồng nhau.
 */
@Composable
fun IncomeExpenseChart(points: List<FlowPoint>, style: ChartStyle) {
    if (points.isEmpty()) return
    var selected by remember(points) { mutableIntStateOf(points.indexOfLast { it.income > 0 || it.expense > 0 }) }
    val ticks = ChartAxis.niceTicks(points.maxOf { maxOf(it.income, it.expense) })
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val colors = ChartColors(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.outlineVariant, IncomeColor, ExpenseColor)
    val frame = remember { FrameRef() }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(
            Modifier.fillMaxWidth().height(PLOT_HEIGHT + LABEL_HEIGHT)
                .semantics { contentDescription = "Biểu đồ thu, chi và tỷ lệ tiết kiệm theo ${points.size} mốc" }
                .pointerInput(points) {
                    detectTapGestures { o -> frame.value?.let { f -> selected = ((o.x - f.left) / f.slot).toInt().coerceIn(0, points.lastIndex) } }
                },
        ) {
            val f = layoutFrame(measurer, labelStyle, ticks, points.size).also { frame.value = it }
            drawGrid(f, measurer, labelStyle, ticks, colors.grid)
            if (selected in points.indices) drawRect(colors.highlight, Offset(f.left + selected * f.slot, 0f), Size(f.slot, f.height))
            val top = ticks.last().toFloat()
            val income = points.map { it.income / top }
            val expense = points.map { it.expense.coerceAtLeast(0) / top }
            if (style == ChartStyle.BAR) {
                drawBars(f, income, colors.income, offset = -1)
                drawBars(f, expense, colors.expense, offset = 0)
            } else {
                drawLine(f, income, colors.income, dots = points.size <= MAX_DOT_POINTS)
                drawLine(f, expense, colors.expense, dots = points.size <= MAX_DOT_POINTS)
            }
            drawSavingRate(f, points.map { it.savingRate }, colors.expense)
            drawAxisLabels(f, measurer, labelStyle, points.map { it.label })
        }
        ChartSummary(points, selected)
    }
}

/** Số liệu mốc đang chọn, tỷ lệ tiết kiệm cả kỳ và chú thích màu. */
@Composable
private fun ChartSummary(points: List<FlowPoint>, selected: Int) {
    points.getOrNull(selected)?.let { p ->
        Text(
            "${p.title}: Thu ${Money.compact(p.income)} · Chi ${Money.compact(p.expense)} · Còn ${Money.compact(p.income - p.expense)}" +
                " · Tiết kiệm ${p.savingRate?.let(Money::percent) ?: "—"}",
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    FlowTimeline.savingRate(points)?.let { rate ->
        Text(
            "Tỷ lệ tiết kiệm cả kỳ: ${Money.percent(rate)}", style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold, color = if (rate >= 0) IncomeColor else ExpenseColor,
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Legend(IncomeColor, "Thu nhập")
        Legend(ExpenseColor, "Chi tiêu")
        Legend(SavingColor, "Tỷ lệ tiết kiệm (%)")
    }
}

private class ChartColors(val highlight: Color, val grid: Color, val income: Color, val expense: Color)

/** Khung vẽ lần gần nhất, để quy đổi toạ độ chạm (không phải state: đổi khung không cần vẽ lại). */
private class FrameRef(var value: Frame? = null)

private fun DrawScope.layoutFrame(measurer: TextMeasurer, style: TextStyle, ticks: List<Long>, count: Int): Frame {
    val gap = GUTTER_GAP.toPx()
    val left = ticks.maxOf { measurer.measure(Money.compact(it), style).size.width } + gap
    val right = measurer.measure("100%", style).size.width + gap
    return Frame(left, size.width - left - right, size.height - LABEL_HEIGHT.toPx(), count)
}

/** Đường kẻ ngang tại mỗi vạch; số tiền bên trái, % tiết kiệm (0/50/100) bên phải. */
private fun DrawScope.drawGrid(f: Frame, measurer: TextMeasurer, style: TextStyle, ticks: List<Long>, grid: Color) {
    val top = ticks.last().toFloat()
    ticks.forEach { t ->
        val y = f.y(t / top)
        drawLine(grid, Offset(f.left, y), Offset(f.left + f.width, y), strokeWidth = 1.dp.toPx())
        val text = measurer.measure(Money.compact(t), style)
        drawText(text, topLeft = Offset(f.left - GUTTER_GAP.toPx() - text.size.width, (y - text.size.height / 2f).coerceIn(0f, f.height)))
    }
    val rateStyle = style.copy(color = SavingColor)
    RATE_TICKS.forEach { r ->
        val text = measurer.measure("$r%", rateStyle)
        val y = f.y((r / FULL_RATE).toFloat())
        drawText(text, topLeft = Offset(f.left + f.width + GUTTER_GAP.toPx(), (y - text.size.height / 2f).coerceIn(0f, f.height)))
    }
}

/** Đường tỷ lệ tiết kiệm; đứt quãng ở mốc không có thu; mốc chi vượt thu (tỷ lệ âm) ghim ở 0% bằng chấm đỏ. */
private fun DrawScope.drawSavingRate(f: Frame, rates: List<Double?>, negative: Color) {
    val path = Path()
    var open = false
    rates.forEachIndexed { i, rate ->
        if (rate == null) { open = false; return@forEachIndexed }
        val p = Offset(f.left + i * f.slot + f.slot / 2, f.y((rate / FULL_RATE).toFloat()))
        if (open) path.lineTo(p.x, p.y) else path.moveTo(p.x, p.y)
        open = true
        drawCircle(if (rate < 0) negative else SavingColor, radius = 3.dp.toPx(), center = p)
    }
    drawPath(path, SavingColor, style = Stroke(width = 2.dp.toPx()))
}

/** Mỗi mốc hai cột cạnh nhau: [offset] = -1 cột bên trái tâm mốc, 0 cột bên phải. */
private fun DrawScope.drawBars(f: Frame, values: List<Float>, color: Color, offset: Int) {
    val width = f.slot * 0.32f
    values.forEachIndexed { i, fraction ->
        if (fraction <= 0f) return@forEachIndexed
        val h = (f.height * fraction.coerceAtMost(1f)).coerceAtLeast(1.dp.toPx())
        val left = f.left + i * f.slot + f.slot / 2 + offset * width
        drawRoundRect(color, Offset(left, f.height - h), Size(width, h), CornerRadius(width / 4))
    }
}

private fun DrawScope.drawLine(f: Frame, values: List<Float>, color: Color, dots: Boolean) {
    val pts = values.mapIndexed { i, v -> Offset(f.left + i * f.slot + f.slot / 2, f.y(v)) }
    val path = Path().apply {
        pts.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }
    }
    drawPath(path, color, style = Stroke(width = 2.5.dp.toPx()))
    if (dots) pts.forEach { drawCircle(color, radius = 3.dp.toPx(), center = it) }
}

private fun DrawScope.drawAxisLabels(f: Frame, measurer: TextMeasurer, style: TextStyle, labels: List<String>) {
    val stride = (labels.size + MAX_AXIS_LABELS - 1) / MAX_AXIS_LABELS
    labels.forEachIndexed { i, label ->
        if (i % stride != 0) return@forEachIndexed
        val layout = measurer.measure(label, style)
        val x = (f.left + i * f.slot + f.slot / 2 - layout.size.width / 2f).coerceIn(0f, size.width - layout.size.width)
        drawText(layout, topLeft = Offset(x, f.height + 4.dp.toPx()))
    }
}

@Composable
private fun Legend(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(10.dp).background(color, CircleShape))
        Text(text, style = MaterialTheme.typography.bodySmall)
    }
}
