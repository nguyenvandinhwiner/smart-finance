package vn.smartfinance.ui.feature.report

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import vn.smartfinance.domain.finance.HeatDay
import vn.smartfinance.domain.finance.ReportCalculator
import vn.smartfinance.domain.finance.SpendingHeatmap
import vn.smartfinance.ui.theme.ExpenseColor
import java.time.LocalDate

private val WEEKDAYS = listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN")
private val ALPHAS = listOf(0f, 0.22f, 0.45f, 0.7f, 1f)
private val CELL_SHAPE = RoundedCornerShape(6.dp)

/** Lưới tháng (tuần bắt đầu thứ Hai); ô càng đậm chi càng nhiều. Chạm một ngày để xem giao dịch. */
@Composable
fun SpendingHeatmapCalendar(heatmap: SpendingHeatmap, selected: LocalDate?, onSelect: (LocalDate) -> Unit) {
    val lead = heatmap.month.atDay(1).dayOfWeek.value - 1
    val cells: List<HeatDay?> = List(lead) { null } + heatmap.days
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            WEEKDAYS.forEach {
                Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall)
            }
        }
        cells.chunked(WEEKDAYS.size).forEach { week ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                week.forEach { day ->
                    if (day == null) Spacer(Modifier.weight(1f)) else HeatCell(day, day.date == selected, Modifier.weight(1f), onSelect)
                }
                repeat(WEEKDAYS.size - week.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Legend()
    }
}

@Composable
private fun HeatCell(day: HeatDay, selected: Boolean, modifier: Modifier, onSelect: (LocalDate) -> Unit) {
    val base = if (day.level == 0) MaterialTheme.colorScheme.surfaceVariant else ExpenseColor.copy(alpha = ALPHAS[day.level])
    val border = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent
    Box(
        modifier.aspectRatio(1f).background(base, CELL_SHAPE).border(2.dp, border, CELL_SHAPE).clickable { onSelect(day.date) },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            day.date.dayOfMonth.toString(),
            style = MaterialTheme.typography.labelMedium,
            color = if (day.level >= 3) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun Legend() {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
        Text("Ít ", style = MaterialTheme.typography.labelSmall)
        (0..ReportCalculator.HEAT_LEVELS).forEach { level ->
            val color = if (level == 0) MaterialTheme.colorScheme.surfaceVariant else ExpenseColor.copy(alpha = ALPHAS[level])
            Box(Modifier.size(12.dp).background(color, RoundedCornerShape(3.dp)))
            Spacer(Modifier.size(3.dp))
        }
        Text(" Nhiều", style = MaterialTheme.typography.labelSmall)
    }
}
