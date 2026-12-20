package vn.smartfinance.ui.feature.budget

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import vn.smartfinance.domain.finance.BudgetPace
import vn.smartfinance.domain.finance.BudgetUsage
import vn.smartfinance.domain.finance.BudgetUsageLevel
import vn.smartfinance.ui.theme.ExpenseColor
import vn.smartfinance.ui.theme.WarningColor

@Composable
fun paceColor(pace: BudgetPace): Color = when (pace) {
    BudgetPace.ON_TRACK -> MaterialTheme.colorScheme.primary
    BudgetPace.AHEAD -> WarningColor
    BudgetPace.OVER -> ExpenseColor
}

@Composable
fun usageColor(ratio: Float): Color = when (BudgetUsage.level(ratio.toDouble())) {
    BudgetUsageLevel.NORMAL -> MaterialTheme.colorScheme.primary
    BudgetUsageLevel.NEAR_LIMIT -> WarningColor
    BudgetUsageLevel.OVER -> ExpenseColor
}

/** Thanh tiến độ chi: phần tô màu = tỷ lệ đã chi trên hạn mức; màu theo tỷ lệ (Xanh < 80% ≤ Vàng ≤ 100% < Đỏ). */
@Composable
fun BudgetProgressBar(ratio: Float, modifier: Modifier = Modifier) {
    val fill = usageColor(ratio)
    val track = MaterialTheme.colorScheme.surfaceVariant
    Canvas(modifier.fillMaxWidth().height(BAR_HEIGHT)) {
        val radius = CornerRadius(size.height / 2)
        drawRoundRect(track, size = size, cornerRadius = radius)
        val filled = size.width * ratio.coerceIn(0f, 1f)
        if (filled > 0f) drawRoundRect(fill, size = Size(filled.coerceAtLeast(size.height), size.height), cornerRadius = radius)
    }
}

private val BAR_HEIGHT = 10.dp
