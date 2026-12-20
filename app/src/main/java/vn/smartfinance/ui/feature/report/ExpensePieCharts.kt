package vn.smartfinance.ui.feature.report

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.finance.GroupShare
import vn.smartfinance.domain.finance.MilestoneBreakdown
import vn.smartfinance.ui.components.PieHitTest
import vn.smartfinance.ui.theme.ExpenseColor
import vn.smartfinance.ui.theme.IncomeColor
import kotlin.math.roundToInt

private val PALETTE = listOf(
    Color(0xFFE5485F), Color(0xFF5B6BD8), Color(0xFFF5B014), Color(0xFF20B2AA), Color(0xFFB45CD6),
    Color(0xFFFF8A3D), Color(0xFF3FA7F5), Color(0xFF9CCC65), Color(0xFFEC6FA8), Color(0xFF8D6E63),
)
private val OTHER_COLOR = Color(0xFF7D8A96)

/** Mỗi nhóm chi giữ một màu trên mọi biểu đồ tròn của màn (nhóm lớn ở kỳ đang xem được màu trước). */
class GroupColors(selected: List<GroupShare>, milestones: List<MilestoneBreakdown>) {
    private val order = (selected + milestones.flatMap { it.shares }).filterNot { it.isOther }.map { it.name }.distinct()
    fun of(share: GroupShare): Color = if (share.isOther) OTHER_COLOR else PALETTE[order.indexOf(share.name).coerceAtLeast(0) % PALETTE.size]
}

/**
 * Biểu đồ tròn cơ cấu chi (thu khi [income]) của kỳ đang chọn + chú thích; chạm lát hoặc dòng chú thích → [onOpen] lát đó.
 */
@Composable
fun ExpensePie(shares: List<GroupShare>, colors: GroupColors, income: Boolean = false, onOpen: (GroupShare) -> Unit) {
    if (shares.isEmpty()) {
        Text(if (income) "Chưa có thu nhập trong khoảng này." else "Chưa có khoản chi trong khoảng này.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val total = shares.sumOf { it.amount }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.align(Alignment.CenterHorizontally)) {
            Donut(shares, colors, (if (income) "+" else "−") + Money.compact(total), size = 190.dp, centerSize = 18.sp, labels = true, onTap = onOpen)
        }
        Text(
            "Chạm vào lát hoặc dòng bên dưới để xem giao dịch", Modifier.align(Alignment.CenterHorizontally),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        shares.firstOrNull { !it.isOther }?.let {
            val text = if (income) "Nguồn thu lớn nhất: ${it.name} — ${Money.percent(it.percent)} tổng thu"
            else "Chi lớn nhất: ${it.name} — ${Money.percent(it.percent)} tổng chi"
            Text(text, fontWeight = FontWeight.Bold)
        }
        shares.forEach { share -> LegendLine(share, colors.of(share), income) { onOpen(share) } }
    }
}

@Composable
private fun LegendLine(share: GroupShare, color: Color, income: Boolean, onClick: () -> Unit) {
    Row(Modifier.clickable(onClick = onClick).padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(12.dp).clip(CircleShape).background(color))
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Text(share.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
            change(share, income)?.let { (text, bad) ->
                Text(text, style = MaterialTheme.typography.bodySmall, color = if (bad) ExpenseColor else IncomeColor)
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(Money.compact(share.amount), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
            Text(Money.percent(share.percent), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** "▲ +1,2tr so với kỳ trước"; cặp thứ hai = xấu (tô đỏ): chi tăng, hoặc thu giảm khi [income]. */
private fun change(share: GroupShare, income: Boolean): Pair<String, Boolean>? {
    val before = share.previous ?: return null
    if (before == 0L) return "Mới so với kỳ trước" to !income
    val delta = share.amount - before
    if (delta == 0L) return "Không đổi so với kỳ trước" to false
    val pct = Money.percent(delta * 100.0 / before)
    return (if (delta > 0) "▲ +" else "▼ −") + Money.compact(kotlin.math.abs(delta)) + " ($pct) so với kỳ trước" to ((delta > 0) != income)
}

/** Dải biểu đồ tròn nhỏ của các mốc (tháng, quý, từng năm, từ đầu đến nay) để so sánh nhóm nào chiếm nhiều nhất. */
@Composable
fun MilestonePies(
    milestones: List<MilestoneBreakdown>, colors: GroupColors, income: Boolean = false, onOpen: (GroupShare, MilestoneBreakdown) -> Unit,
) {
    if (milestones.isEmpty()) {
        Text(if (income) "Chưa có dữ liệu thu nhập." else "Chưa có dữ liệu chi tiêu.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        milestones.forEach { m ->
            Column(Modifier.width(132.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(m.label, style = MaterialTheme.typography.labelLarge)
                Donut(m.shares, colors, Money.compact(m.total), size = 110.dp, centerSize = 12.sp, labels = false) { onOpen(it, m) }
                m.largest?.let { top ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(colors.of(top)))
                        Text(
                            " ${top.name} ${top.percent.roundToInt()}%", maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Donut(
    shares: List<GroupShare>, colors: GroupColors, center: String, size: Dp, centerSize: TextUnit, labels: Boolean, onTap: (GroupShare) -> Unit,
) {
    val measurer = rememberTextMeasurer()
    val onSurface = MaterialTheme.colorScheme.onSurface
    val sliceColors = shares.map(colors::of)
    val tap = Modifier.pointerInput(shares) {
        detectTapGestures { o ->
            PieHitTest.sliceAt(o.x, o.y, this.size.width.toFloat(), this.size.height.toFloat(), shares.map { it.percent }, TAP_INNER_RATIO)
                ?.let { onTap(shares[it]) }
        }
    }
    Canvas(Modifier.size(size).then(tap)) {
        val stroke = this.size.minDimension * STROKE_RATIO
        val radius = (this.size.minDimension - stroke) / 2
        val topLeft = Offset(this.size.width / 2 - radius, this.size.height / 2 - radius)
        var start = -90f
        shares.forEachIndexed { i, share ->
            val sweep = (share.percent * DEGREES_PER_PERCENT).toFloat()
            drawArc(sliceColors[i], start, (sweep - GAP).coerceAtLeast(MIN_SWEEP), useCenter = false, topLeft = topLeft,
                size = Size(radius * 2, radius * 2), style = Stroke(stroke))
            if (labels && share.percent >= MIN_LABEL_PERCENT) {
                val rad = Math.toRadians((start + sweep / 2).toDouble())
                val text = measurer.measure("${share.percent.roundToInt()}%", TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White))
                val x = this.size.width / 2 + radius * kotlin.math.cos(rad).toFloat() - text.size.width / 2
                val y = this.size.height / 2 + radius * kotlin.math.sin(rad).toFloat() - text.size.height / 2
                drawText(text, topLeft = Offset(x, y))
            }
            start += sweep
        }
        val text = measurer.measure(center, TextStyle(fontSize = centerSize, fontWeight = FontWeight.Bold, color = onSurface))
        drawText(text, topLeft = Offset((this.size.width - text.size.width) / 2, (this.size.height - text.size.height) / 2))
    }
}

private const val STROKE_RATIO = 0.24f
private const val DEGREES_PER_PERCENT = 3.6
private const val GAP = 1.5f
private const val MIN_SWEEP = 0.5f
private const val MIN_LABEL_PERCENT = 6.0
/** Lỗ giữa thật = 1 − 2×[STROKE_RATIO] ≈ 0,52; nhận chạm rộng hơn vào trong cho dễ trúng lát. */
private const val TAP_INNER_RATIO = 0.35f
