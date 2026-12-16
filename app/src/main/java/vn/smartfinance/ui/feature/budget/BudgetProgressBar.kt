package vn.smartfinance.ui.feature.budget

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.dp
import vn.smartfinance.domain.finance.BudgetPace
import vn.smartfinance.ui.theme.ExpenseColor
import vn.smartfinance.ui.theme.WarningColor

@Composable
fun paceColor(pace: BudgetPace): Color = when (pace) {
    BudgetPace.ON_TRACK -> MaterialTheme.colorScheme.primary
    BudgetPace.AHEAD -> WarningColor
    BudgetPace.OVER -> ExpenseColor
}

/**
 * Thanh tiến độ chi + mũi tên tam giác bên dưới chỉ phần tháng đã trôi qua.
 * Thanh vượt qua mũi tên ⇒ đang chi nhanh hơn thời gian (màu Vàng); vượt 100% ⇒ Đỏ.
 */
@Composable
fun BudgetProgressBar(ratio: Float, timeFraction: Float?, pace: BudgetPace, modifier: Modifier = Modifier) {
    val fill = paceColor(pace)
    val track = MaterialTheme.colorScheme.surfaceVariant
    val marker = MaterialTheme.colorScheme.onSurface
    Canvas(modifier.fillMaxWidth().height(BAR_HEIGHT + ARROW_HEIGHT + 2.dp)) {
        val barHeight = BAR_HEIGHT.toPx()
        val radius = CornerRadius(barHeight / 2)
        drawRoundRect(track, size = Size(size.width, barHeight), cornerRadius = radius)
        val filled = size.width * ratio.coerceIn(0f, 1f)
        if (filled > 0f) drawRoundRect(fill, size = Size(filled.coerceAtLeast(barHeight), barHeight), cornerRadius = radius)
        timeFraction?.let { fraction ->
            val x = size.width * fraction.coerceIn(0f, 1f)
            val top = barHeight + 2.dp.toPx()
            val half = ARROW_HEIGHT.toPx() * 0.6f
            val arrow = Path().apply {
                moveTo(x, top)
                lineTo(x - half, top + ARROW_HEIGHT.toPx())
                lineTo(x + half, top + ARROW_HEIGHT.toPx())
                close()
            }
            drawPath(arrow, marker)
            drawLine(marker.copy(alpha = 0.5f), Offset(x, 0f), Offset(x, barHeight), strokeWidth = 1.dp.toPx())
        }
    }
}

private val BAR_HEIGHT = 10.dp
private val ARROW_HEIGHT = 7.dp
