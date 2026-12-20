package vn.smartfinance.ui.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.finance.BudgetLine
import vn.smartfinance.domain.finance.BudgetOverview
import vn.smartfinance.domain.finance.SpendingSlice
import vn.smartfinance.ui.components.PieHitTest
import vn.smartfinance.ui.feature.budget.BudgetProgressBar
import vn.smartfinance.ui.theme.ExpenseColor
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Màu lát theo thứ hạng (đỏ hồng, chàm, vàng) và "Khác" xanh lá như mẫu — dễ phân biệt hơn màu danh mục. */
private val SLICE_COLORS = listOf(Color(0xFFE5485F), Color(0xFF5B6BD8), Color(0xFFF5B014))
private val OTHER_COLOR = Color(0xFF22C979)

private fun sliceColor(slice: SpendingSlice, index: Int): Color =
    if (slice.category == null) OTHER_COLOR else SLICE_COLORS[index % SLICE_COLORS.size]

@Composable
private fun DashboardCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(
        modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) { Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() } }
}

/** "CHI TIÊU THÁNG m/yyyy": tổng chi (đỏ), donut 3 nhóm lớn nhất + Khác; chạm lát/chú thích → [onSlice]. */
@Composable
fun MonthSpendingCard(dashboard: HomeDashboardState, onClick: () -> Unit, onSlice: (SpendingSlice) -> Unit) {
    DashboardCard(Modifier.clickable(onClick = onClick)) {
        CardLabel("CHI TIÊU THÁNG ${dashboard.month.monthValue}/${dashboard.month.year}")
        Text(
            if (dashboard.monthExpense > 0) "−${Money.format(dashboard.monthExpense)}" else Money.format(0),
            style = MaterialTheme.typography.headlineMedium, color = if (dashboard.monthExpense > 0) ExpenseColor else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (dashboard.slices.isEmpty()) {
            Text("Chưa có khoản chi nào trong tháng.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@DashboardCard
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            val slices = dashboard.slices
            val tap = Modifier.pointerInput(slices) {
                detectTapGestures { o ->
                    PieHitTest.sliceAt(o.x, o.y, size.width.toFloat(), size.height.toFloat(), slices.map { it.percent }, TAP_INNER_RATIO)
                        ?.let { onSlice(slices[it]) }
                }
            }
            SpendingDonut(slices, "−" + Money.compact(dashboard.monthExpense), Modifier.size(150.dp).then(tap))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                slices.forEachIndexed { i, slice -> LegendRow(slice, sliceColor(slice, i)) { onSlice(slice) } }
            }
        }
    }
}

@Composable
private fun LegendRow(slice: SpendingSlice, color: Color, onClick: () -> Unit) {
    Row(Modifier.clickable(onClick = onClick).padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(12.dp).clip(MaterialTheme.shapes.extraSmall).background(color))
        Text(slice.category?.name ?: "Khác", Modifier.weight(1f).padding(start = 8.dp), maxLines = 1, style = MaterialTheme.typography.bodyMedium)
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("${slice.percent.roundToInt()}%") }
                withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant)) { append(" (${Money.compact(slice.amount)})") }
            },
            style = MaterialTheme.typography.bodyMedium, maxLines = 1,
        )
    }
}

/** Donut có nhãn % trên từng lát (lát ≥ 6% mới ghi) và tổng chi ở giữa. */
@Composable
private fun SpendingDonut(slices: List<SpendingSlice>, center: String, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    val onSurface = MaterialTheme.colorScheme.onSurface
    val colors = slices.mapIndexed { i, s -> sliceColor(s, i) }
    Canvas(modifier) {
        val stroke = size.minDimension * 0.22f
        val radius = (size.minDimension - stroke) / 2
        var start = -90f
        slices.forEachIndexed { i, slice ->
            val sweep = (slice.percent * 3.6).toFloat()
            drawArc(
                colors[i], start, (sweep - 1.5f).coerceAtLeast(0.5f), useCenter = false,
                topLeft = Offset(size.width / 2 - radius, size.height / 2 - radius), size = Size(radius * 2, radius * 2),
                style = Stroke(stroke, cap = StrokeCap.Butt),
            )
            if (slice.percent >= MIN_LABEL_PERCENT) drawLabel(measurer, "${slice.percent.roundToInt()}%", start + sweep / 2, radius)
            start += sweep
        }
        val text = measurer.measure(center, TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Bold, color = onSurface))
        drawText(text, topLeft = Offset((size.width - text.size.width) / 2, (size.height - text.size.height) / 2))
    }
}

private fun DrawScope.drawLabel(measurer: TextMeasurer, label: String, angle: Float, radius: Float) {
    val rad = Math.toRadians(angle.toDouble())
    val text = measurer.measure(label, TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White))
    val x = size.width / 2 + radius * cos(rad).toFloat() - text.size.width / 2
    val y = size.height / 2 + radius * sin(rad).toFloat() - text.size.height / 2
    drawText(text, topLeft = Offset(x, y))
}

private const val MIN_LABEL_PERCENT = 6.0
/** Lỗ giữa thật ≈ 0,56 bán kính (nét 22%); nhận chạm rộng hơn vào trong cho dễ trúng lát. */
private const val TAP_INNER_RATIO = 0.4f
private const val MAX_BUDGET_LINES = 3

/** "NGÂN SÁCH ĐÃ DÙNG": tổng ngân sách + tối đa 3 nhóm có hạn mức, thanh tiến độ có mũi tên ngày. */
@Composable
fun BudgetUsedCard(overview: BudgetOverview?, onOpen: () -> Unit) {
    DashboardCard(Modifier.clickable(onClick = onOpen)) {
        Column {
            CardLabel("NGÂN SÁCH ĐÃ DÙNG")
            Text("Theo dõi hạn mức tháng", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val lines = listOfNotNull(overview?.total) + overview?.lines.orEmpty().filter { !it.isChild && it.limit != null }
            .sortedByDescending { it.spent.toDouble() / (it.limit ?: 1) }.take(MAX_BUDGET_LINES)
        if (overview == null || lines.isEmpty()) {
            Text("Chưa đặt hạn mức chi tiêu cho tháng này.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = onOpen, contentPadding = PaddingValues(0.dp)) { Text("Đặt ngân sách") }
            return@DashboardCard
        }
        lines.forEach { line -> BudgetRow(line) }
    }
}

@Composable
private fun BudgetRow(line: BudgetLine) {
    val limit = line.limit ?: return
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(line.category?.name ?: "Tổng ngân sách tháng", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = 1)
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(Money.format(line.spent).removeSuffix(" ₫")) }
                    withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant)) { append(" / ${Money.format(limit)}") }
                },
                style = MaterialTheme.typography.bodyMedium, maxLines = 1,
            )
        }
        BudgetProgressBar((line.spent.toDouble() / limit).toFloat())
    }
}
