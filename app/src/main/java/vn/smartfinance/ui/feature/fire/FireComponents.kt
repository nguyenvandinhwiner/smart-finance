package vn.smartfinance.ui.feature.fire

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.finance.AllocationGroup
import vn.smartfinance.domain.finance.FireCalculator
import vn.smartfinance.domain.finance.FireScenario
import vn.smartfinance.ui.components.appZone
import java.time.LocalDate

/** Vòng tiến độ (tài sản / mục tiêu chuẩn) + các số chính của kịch bản đang áp dụng. */
@Composable
fun FireProgress(state: FireUiState, applied: ScenarioResult) {
    val target = applied.standard.fiNumber
    val percent = FireCalculator.progressPercent(state.capital, target)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        ProgressRing(percent, "${Money.compact(state.capital)} / ${Money.compact(target)}")
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            StackedStat("Tài sản hiện tại", Money.format(state.capital), breakdown(state))
            StackedStat("Tiết kiệm hằng tháng", Money.format(applied.contribution))
            StackedStat("Lợi suất kỳ vọng", "${rateText(applied.returnBps)}/năm")
            StackedStat("Dự kiến đạt mốc", reachText(applied.standard.monthsToReach))
        }
    }
}

/** Nhãn nhỏ phía trên, số đậm phía dưới (cột hẹp cạnh vòng tiến độ). */
@Composable
private fun StackedStat(label: String, value: String, note: String? = null) {
    Column {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
        note?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

/** "560tr Ví, 7,2tr TK, 160tr CK" — các phần dương của tài sản. */
private fun breakdown(state: FireUiState): String? =
    state.summary?.slices?.takeIf { it.size > 1 }?.joinToString(", ") { "${Money.compact(it.value)} ${SHORT[it.group]}" }

private val SHORT = mapOf(
    AllocationGroup.WALLETS to "Ví", AllocationGroup.SAVINGS to "TK", AllocationGroup.RECEIVABLES to "Cho vay",
    AllocationGroup.STOCK to "CK", AllocationGroup.GOLD to "Vàng", AllocationGroup.CRYPTO to "Crypto",
)

@Composable
private fun ProgressRing(percent: Double, caption: String) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    Box(Modifier.size(118.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(118.dp)) {
            val stroke = 11.dp.toPx()
            val box = Size(size.width - stroke, size.height - stroke)
            val origin = Offset(stroke / 2, stroke / 2)
            drawArc(track, 0f, 360f, false, origin, box, style = Stroke(stroke))
            drawArc(STANDARD_COLOR, -90f, (percent * 3.6).toFloat().coerceAtLeast(2f), false, origin, box, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(Money.percent(percent), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = STANDARD_COLOR)
            Text(caption, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 14.dp))
        }
    }
}

/** 3 thẻ kịch bản; thẻ đang áp dụng viền xanh + nhãn "Đang áp dụng". Chạm để áp dụng. */
@Composable
fun ScenarioCards(results: List<ScenarioResult>, applied: FireScenario, onApply: (FireScenario) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        results.forEach { r -> ScenarioCard(r, r.scenario == applied, Modifier.weight(1f)) { onApply(r.scenario) } }
    }
}

@Composable
private fun ScenarioCard(r: ScenarioResult, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    Box(modifier.padding(bottom = 10.dp)) {
        Surface(
            Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onClick),
            shape = MaterialTheme.shapes.small,
            color = if (selected) primary.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) primary else MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(Modifier.padding(horizontal = 8.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(r.scenario.label, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                Text("${rateText(r.returnBps)}/năm, ${Money.compact(r.contribution)}/tháng", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                val months = r.standard.monthsToReach
                Text(
                    when (months) { null -> "Chưa đạt"; 0 -> "Đã đạt"; else -> "Đạt năm ${LocalDate.now(appZone).plusMonths(months.toLong()).year}" },
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), modifier = Modifier.padding(top = 8.dp),
                )
                Text(months?.takeIf { it > 0 }?.let { "(~${yearsText(it)} năm)" } ?: "(> ${FireCalculator.MAX_YEARS} năm)".takeIf { months == null } ?: "",
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (selected) {
            Surface(Modifier.align(Alignment.BottomCenter).offset(y = 10.dp), shape = MaterialTheme.shapes.small, color = primary) {
                Text("Đang áp dụng", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
            }
        }
    }
}
