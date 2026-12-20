package vn.smartfinance.ui.feature.fire

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.finance.FireBaseline
import vn.smartfinance.domain.finance.FireCalculator
import vn.smartfinance.ui.components.BackTopBar
import vn.smartfinance.ui.components.SectionCard
import vn.smartfinance.ui.components.appZone
import vn.smartfinance.ui.theme.IncomeColor
import java.time.LocalDate
import kotlin.math.roundToLong

/** Lộ trình Tự do Tài chính (FIRE) theo mẫu `giao dien/`: tiến độ, dự phóng, 3 kịch bản, thu nhập thụ động. */
@Composable
fun FireScreen(onBack: () -> Unit, viewModel: FireViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var info by remember { mutableStateOf(false) }
    Scaffold(
        topBar = {
            BackTopBar("Lộ Trình Tự Do Tài Chính", "màn trước", onBack) {
                IconButton(onClick = { info = true }) { Icon(Icons.Outlined.Info, contentDescription = "Giải thích cách tính") }
            }
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val applied = state.applied ?: return@LazyColumn
            val baseline = state.baseline ?: return@LazyColumn
            val year = LocalDate.now(appZone).year
            item(key = "progress") { SectionCard("TIẾN ĐỘ HIỆN TẠI") { FireProgress(state, applied) } }
            item(key = "chart") {
                val values = applied.plan.yearlyCapital.take(MAX_CHART_YEARS + 1)
                SectionCard("BIỂU ĐỒ DỰ PHÓNG TÀI SẢN ($year - ${year + values.size - 1})") {
                    FireProjectionChart(values, year, applied.standard.fiNumber, applied.lean.fiNumber, applied.standard.monthsToReach)
                    Text("FIRE: Financial Independence, Retire Early.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item(key = "scenarios") {
                SectionCard("KỊCH BẢN TÍCH LUỸ") { ScenarioCards(state.scenarios, state.params.applied, viewModel::apply) }
            }
            item(key = "passive") { SectionCard("THU NHẬP THỤ ĐỘNG DỰ KIẾN (Quy tắc 4%)") { PassiveIncome(state, baseline, applied) } }
            item(key = "baseline") { BaselineCard(baseline) }
            item(key = "controls") { SectionCard("Tuỳ chỉnh giả định Kỳ vọng") { Controls(state, viewModel) } }
        }
    }
    if (info) {
        AlertDialog(
            onDismissRequest = { info = false },
            title = { Text("Cách tính") },
            text = { Text(INFO_TEXT) },
            confirmButton = { TextButton(onClick = { info = false }) { Text("Đóng") } },
        )
    }
}

@Composable
private fun PassiveIncome(state: FireUiState, baseline: FireBaseline, applied: ScenarioResult) {
    val atGoal = FireCalculator.monthlyPassiveIncome(applied.standard.fiNumber)
    val today = FireCalculator.monthlyPassiveIncome(state.capital)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row {
            Text("Khi đạt mốc: ", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            Text("${Money.compact(atGoal)}/tháng", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = IncomeColor)
        }
        Text(
            "Đủ trang trải chi tiêu trung bình hiện tại (${Money.compact(baseline.avgMonthlyExpense)}/tháng). " +
                "Tài sản hôm nay đã tạo được khoảng ${Money.compact(today)}/tháng.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun BaselineCard(b: FireBaseline) {
    SectionCard("Số liệu thực tế (${b.months} tháng gần nhất)") {
        Stat("Chi tiêu trung bình / tháng", Money.format(b.avgMonthlyExpense))
        Stat("Thu nhập trung bình / tháng", Money.format(b.avgMonthlyIncome))
        Stat("Tỷ lệ tiết kiệm ròng", b.savingRatePercent?.let(Money::percent) ?: "—")
    }
}

@Composable
private fun Controls(state: FireUiState, viewModel: FireViewModel) {
    val saving = state.baseline?.monthlySaving ?: 0
    val maxContribution = maxOf(saving * 3, MIN_SLIDER_MAX)
    Text("Tiết kiệm mỗi tháng: ${Money.format(state.contribution)}", style = MaterialTheme.typography.bodyMedium)
    Slider(
        value = state.contribution.coerceAtMost(maxContribution).toFloat(),
        onValueChange = { viewModel.setContribution((it / STEP).roundToLong() * STEP) },
        valueRange = 0f..maxContribution.toFloat(),
    )
    Text("Lợi suất kỳ vọng: ${rateText(state.params.returnBps)}/năm", style = MaterialTheme.typography.bodyMedium)
    Slider(
        value = state.params.returnBps.toFloat(),
        onValueChange = { viewModel.setReturn(((it / RETURN_STEP).roundToLong() * RETURN_STEP).toInt()) },
        valueRange = 0f..FireViewModel.MAX_RETURN_BPS.toFloat(),
    )
    Text(
        "Thận trọng = lợi suất −2,5% và tiết kiệm ×5/6; Tối ưu = +2,5% và ×7/6.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Start,
    )
}

@Composable
fun Stat(label: String, value: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), textAlign = TextAlign.End)
    }
}

/** 9,5% — lãi suất theo basis point. */
fun rateText(bps: Int): String = if (bps % 100 == 0) "${bps / 100}%" else "${bps / 100},${(bps % 100).toString().padStart(2, '0').trimEnd('0')}%"

/** "Năm 2036 (~9,5 năm nữa)" / "Đã đạt" / "> 60 năm". */
fun reachText(months: Int?): String = when {
    months == null -> "> ${FireCalculator.MAX_YEARS} năm"
    months == 0 -> "Đã đạt"
    else -> "Năm ${LocalDate.now(appZone).plusMonths(months.toLong()).year} (~${yearsText(months)} năm nữa)"
}

fun yearsText(months: Int): String = Money.percent(months / 12.0).dropLast(1).removeSuffix(",0")

private const val MAX_CHART_YEARS = 30
private const val STEP = 100_000L
private const val RETURN_STEP = 50L
private const val MIN_SLIDER_MAX = 30_000_000L
private const val INFO_TEXT =
    "Mục tiêu Tự do Tiêu chuẩn = chi tiêu 1 năm ÷ 4% (rút 4%/năm). Lean FIRE = chi tiêu 1 năm ÷ 5%. " +
        "Chi tiêu lấy trung bình các tháng đủ gần nhất. Tài sản hiện tại = Tổng Tài Sản Ròng Toàn Diện (gồm đầu tư). " +
        "Dự phóng giả định lãi kép đều hằng tháng và góp thêm mỗi tháng, chỉ mang tính tham khảo."
