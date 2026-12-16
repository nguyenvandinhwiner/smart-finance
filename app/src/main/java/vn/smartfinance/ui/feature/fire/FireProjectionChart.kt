package vn.smartfinance.ui.feature.fire

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import vn.smartfinance.domain.finance.FirePlan

/** Màu theo mức rút vốn 3,5% / 4% / 5% (dùng chung cho đường kẻ và chú thích). */
val TARGET_COLORS = listOf(Color(0xFF4C9AFF), Color(0xFFF5A623), Color(0xFF9B8AFB))

/** Đường vốn dự phóng theo năm + 3 đường ngang FI Number (nét đứt). Canvas tự vẽ (D33). */
@Composable
fun FireProjectionChart(plan: FirePlan, startYear: Int) {
    val line = MaterialTheme.colorScheme.primary
    val values = plan.yearlyCapital
    val maxValue = (values + plan.targets.map { it.fiNumber }).max().coerceAtLeast(1) * HEADROOM
    Canvas(Modifier.fillMaxWidth().height(200.dp)) {
        fun x(i: Int) = if (values.size <= 1) 0f else size.width * i / (values.size - 1)
        fun y(v: Long) = size.height * (1 - (v / maxValue).toFloat().coerceIn(0f, 1f))
        plan.targets.forEachIndexed { i, t ->
            val yy = y(t.fiNumber)
            drawLine(TARGET_COLORS[i % TARGET_COLORS.size], Offset(0f, yy), Offset(size.width, yy), 2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
        }
        val path = Path().apply {
            values.forEachIndexed { i, v -> if (i == 0) moveTo(x(i), y(v)) else lineTo(x(i), y(v)) }
        }
        drawPath(path, line, style = Stroke(3.dp.toPx()))
    }
    Row(Modifier.fillMaxWidth()) {
        val last = startYear + values.size - 1
        listOf(startYear, (startYear + last) / 2, last).distinct().forEach { year ->
            Text("$year", style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
        }
    }
}

private const val HEADROOM = 1.05
