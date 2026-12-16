package vn.smartfinance.ui.feature.report

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.finance.CashflowReport
import vn.smartfinance.ui.components.parseHexColor
import vn.smartfinance.ui.theme.ExpenseColor
import vn.smartfinance.ui.theme.IncomeColor

private val CHART_HEIGHT = 160.dp
private val REST_COLOR = Color(0xFF7F8C8D)

/** Cột đôi Thu (xanh) – Chi (đỏ) theo kỳ. Chạm một cột để xem số liệu kỳ đó. */
@Composable
fun IncomeExpenseBars(report: CashflowReport) {
    val buckets = report.buckets
    var selected by remember(report) { mutableIntStateOf(buckets.indexOfLast { it.income > 0 || it.expense > 0 }) }
    val max = buckets.maxOfOrNull { maxOf(it.income, it.expense) }?.coerceAtLeast(1) ?: 1
    val highlight = MaterialTheme.colorScheme.surfaceVariant
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Canvas(Modifier.fillMaxWidth().height(CHART_HEIGHT).pointerInput(buckets.size) {
            detectTapGestures { selected = (it.x / (size.width.toFloat() / buckets.size)).toInt().coerceIn(0, buckets.lastIndex) }
        }) {
            val slot = size.width / buckets.size
            val bar = slot * 0.3f
            buckets.forEachIndexed { i, b ->
                val left = i * slot
                if (i == selected) drawRect(highlight, Offset(left, 0f), Size(slot, size.height))
                drawBar(IncomeColor, left + slot / 2 - bar, bar, b.income.toFloat() / max)
                drawBar(ExpenseColor, left + slot / 2, bar, b.expense.coerceAtLeast(0).toFloat() / max)
            }
        }
        AxisLabels(buckets.map { it.label })
        buckets.getOrNull(selected)?.let { b ->
            Text(
                "${b.label}: Thu ${Money.compact(b.income)} · Chi ${Money.compact(b.expense)} · Còn ${Money.compact(b.income - b.expense)}",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/** Cột chồng: chi theo các danh mục lớn nhất mỗi kỳ — thấy danh mục nào đang tăng/giảm. */
@Composable
fun CategoryTrendBars(report: CashflowReport) {
    val colors = report.categories.map { parseHexColor(it.color) } + REST_COLOR
    val max = report.buckets.maxOfOrNull { it.stack.sum() }?.coerceAtLeast(1) ?: 1
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Canvas(Modifier.fillMaxWidth().height(CHART_HEIGHT)) {
            val slot = size.width / report.buckets.size
            val bar = slot * 0.55f
            report.buckets.forEachIndexed { i, b ->
                var top = size.height
                b.stack.forEachIndexed { k, value ->
                    if (value > 0) {
                        val h = size.height * value / max
                        top -= h
                        drawRect(colors[k], Offset(i * slot + (slot - bar) / 2, top), Size(bar, h))
                    }
                }
            }
        }
        AxisLabels(report.buckets.map { it.label })
        val names = report.categories.map { it.name } + "Còn lại"
        names.zip(report.categoryTotals).forEachIndexed { k, (name, total) ->
            if (total > 0) LegendRow(colors[k], name, total)
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBar(color: Color, left: Float, width: Float, fraction: Float) {
    if (fraction <= 0f) return
    val h = size.height * fraction.coerceAtMost(1f)
    drawRoundRect(color, Offset(left, size.height - h), Size(width, h), CornerRadius(width / 4))
}

@Composable
fun AxisLabels(labels: List<String>) {
    Row(Modifier.fillMaxWidth()) {
        labels.forEach {
            Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }
}

@Composable
private fun LegendRow(color: Color, name: String, total: Long) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(color, CircleShape))
        Spacer(Modifier.width(8.dp))
        Text(name, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        Text(Money.compact(total), style = MaterialTheme.typography.bodySmall)
    }
}
