package vn.smartfinance.ui.feature.report

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.finance.YearForecast
import vn.smartfinance.ui.theme.ExpenseColor
import vn.smartfinance.ui.theme.IncomeColor
import vn.smartfinance.ui.theme.WarningColor
import kotlin.math.cos
import kotlin.math.sin

/**
 * Đồng hồ bán nguyệt: cung màu = chi dự kiến cả năm; vạch trắng = tổng chi năm trước.
 * Thang đo = 1,25 × max(dự báo, năm trước) để kim không chạm hết thang.
 */
@Composable
fun ForecastGauge(forecast: YearForecast) {
    val scale = (maxOf(forecast.forecast, forecast.lastYearTotal) * 5 / 4).coerceAtLeast(1)
    val valueFraction = (forecast.forecast.toDouble() / scale).toFloat()
    val lastFraction = (forecast.lastYearTotal.toDouble() / scale).toFloat()
    val over = forecast.lastYearTotal > 0 && forecast.forecast > forecast.lastYearTotal
    val arcColor = if (over) WarningColor else MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceVariant
    val tick = MaterialTheme.colorScheme.onSurface
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.fillMaxWidth(0.8f).aspectRatio(2f), contentAlignment = Alignment.BottomCenter) {
            Canvas(Modifier.fillMaxWidth().aspectRatio(2f)) {
                val stroke = 18.dp.toPx()
                val diameter = size.width - stroke
                val topLeft = Offset(stroke / 2, stroke / 2)
                val arcSize = Size(diameter, diameter)
                drawArc(track, 180f, 180f, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                if (valueFraction > 0f) {
                    drawArc(arcColor, 180f, 180f * valueFraction, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                }
                if (forecast.lastYearTotal > 0) {
                    val angle = Math.toRadians(180.0 + 180.0 * lastFraction)
                    val center = Offset(size.width / 2, stroke / 2 + diameter / 2)
                    val inner = diameter / 2 - stroke
                    val outer = diameter / 2 + stroke / 2
                    drawLine(
                        tick,
                        center + Offset((cos(angle) * inner).toFloat(), (sin(angle) * inner).toFloat()),
                        center + Offset((cos(angle) * outer).toFloat(), (sin(angle) * outer).toFloat()),
                        strokeWidth = 3.dp.toPx(),
                    )
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(Money.compact(forecast.forecast), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
                Text("dự kiến chi cả năm ${forecast.year}", style = MaterialTheme.typography.bodySmall)
            }
        }
        Text(
            "Đã chi ${Money.compact(forecast.spentToDate)} · Năm trước ${Money.compact(forecast.lastYearTotal)} (vạch trắng)",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ChangeLine(forecast.changePercent)
    }
}

@Composable
private fun ChangeLine(percent: Int?) {
    val (text, color) = when {
        percent == null -> "Chưa có dữ liệu cùng kỳ năm trước" to MaterialTheme.colorScheme.onSurfaceVariant
        percent > 0 -> "▲ Chi nhiều hơn $percent% so với cùng kỳ năm trước" to ExpenseColor
        percent < 0 -> "▼ Chi ít hơn ${-percent}% so với cùng kỳ năm trước" to IncomeColor
        else -> "Bằng cùng kỳ năm trước" to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(text, color = color, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 2.dp))
}
