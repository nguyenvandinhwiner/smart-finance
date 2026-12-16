package vn.smartfinance.ui.feature.fire

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.finance.FireBaseline
import vn.smartfinance.domain.finance.FireTarget
import vn.smartfinance.ui.components.BackTopBar
import vn.smartfinance.ui.components.SectionCard
import vn.smartfinance.ui.components.appZone
import java.time.LocalDate
import kotlin.math.roundToLong

/** Bảng điều khiển Tự do Tài chính (FIRE) — Bước 7. */
@Composable
fun FireScreen(onBack: () -> Unit, viewModel: FireViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(topBar = { BackTopBar("Tự do Tài chính", "Khác", onBack) }) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val baseline = state.baseline ?: return@LazyColumn
            item(key = "baseline") { BaselineCard(baseline, state.capital) }
            state.plan?.let { plan ->
                item(key = "targets") {
                    SectionCard("Con số Tự do Tài chính (FI Number)") {
                        plan.targets.forEachIndexed { i, t -> TargetRow(t, TARGET_COLORS[i % TARGET_COLORS.size]) }
                    }
                }
                item(key = "chart") {
                    SectionCard("Dự phóng tài sản") {
                        FireProjectionChart(plan, LocalDate.now(appZone).year)
                        Controls(state, viewModel)
                    }
                }
            }
            item(key = "note") {
                Text(
                    "FI Number = chi tiêu 1 năm ÷ tỷ lệ rút vốn an toàn. Vốn hiện tại = Tổng Tài Sản Ròng Toàn Diện. " +
                        "Dự phóng giả định lãi kép đều hằng tháng, chỉ mang tính tham khảo.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }
    }
}

@Composable
private fun BaselineCard(b: FireBaseline, capital: Long) {
    SectionCard("Số liệu thực tế (${b.months} tháng gần nhất)") {
        Stat("Chi tiêu trung bình / tháng", Money.format(b.avgMonthlyExpense))
        Stat("Thu nhập trung bình / tháng", Money.format(b.avgMonthlyIncome))
        Stat("Tỷ lệ tiết kiệm ròng", b.savingRatePercent?.let(Money::percent) ?: "—")
        Stat("Vốn hiện tại", Money.format(capital))
    }
}

@Composable
private fun TargetRow(t: FireTarget, color: androidx.compose.ui.graphics.Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(color, CircleShape))
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text("Rút ${percent(t.withdrawalRateBps)}/năm", style = MaterialTheme.typography.bodyMedium)
            Text(Money.format(t.fiNumber), style = MaterialTheme.typography.titleMedium)
        }
        Text(reachText(t.monthsToReach), style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun Controls(state: FireUiState, viewModel: FireViewModel) {
    val saving = state.baseline?.monthlySaving ?: 0
    val maxContribution = maxOf(saving * 3, MIN_SLIDER_MAX)
    Text("Vốn góp mỗi tháng: ${Money.format(state.contribution)}", style = MaterialTheme.typography.bodyMedium)
    Slider(
        value = state.contribution.coerceAtMost(maxContribution).toFloat(),
        onValueChange = { viewModel.setContribution((it / STEP).roundToLong() * STEP) },
        valueRange = 0f..maxContribution.toFloat(),
    )
    Text("Lợi suất kỳ vọng: ${percent(state.params.returnBps)}/năm", style = MaterialTheme.typography.bodyMedium)
    Slider(
        value = state.params.returnBps.toFloat(),
        onValueChange = { viewModel.setReturn(((it / RETURN_STEP).roundToLong() * RETURN_STEP).toInt()) },
        valueRange = 0f..FireViewModel.MAX_RETURN_BPS.toFloat(),
    )
}

@Composable
private fun Stat(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

private fun percent(bps: Int): String = if (bps % 100 == 0) "${bps / 100}%" else "${bps / 100},${(bps % 100).toString().padStart(2, '0').trimEnd('0')}%"

private fun reachText(months: Int?): String = when {
    months == null -> "> 60 năm"
    months == 0 -> "Đã đạt"
    else -> {
        val reach = LocalDate.now(appZone).plusMonths(months.toLong())
        "${Money.percent(months / 12.0).dropLast(1)} năm (${reach.year})"
    }
}

private const val STEP = 100_000L
private const val RETURN_STEP = 50L
private const val MIN_SLIDER_MAX = 30_000_000L
