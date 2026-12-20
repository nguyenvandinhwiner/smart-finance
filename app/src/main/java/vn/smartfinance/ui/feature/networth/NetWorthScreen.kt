package vn.smartfinance.ui.feature.networth

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.finance.AllocationGroup
import vn.smartfinance.domain.finance.FinancialHealth
import vn.smartfinance.domain.finance.PortfolioSummary
import vn.smartfinance.ui.components.BackTopBar
import vn.smartfinance.ui.components.SectionCard
import vn.smartfinance.ui.theme.ExpenseColor
import vn.smartfinance.ui.theme.IncomeColor
import vn.smartfinance.ui.theme.WarningColor
import kotlin.math.abs

/** "Biểu Đồ Tài Sản Ròng" theo mẫu `giao dien/` (mở từ thẻ Tổng tài sản ròng ở Tổng quan). */
@Composable
fun NetWorthScreen(onBack: () -> Unit, viewModel: NetWorthViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(topBar = { BackTopBar("Biểu Đồ Tài Sản Ròng", "Tổng quan", onBack) { RangeMenu(state, viewModel::setRange) } }) { padding ->
        val summary = state.summary ?: return@Scaffold
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "total") { SectionCard("TỔNG TÀI SẢN RÒNG") { TotalBlock(state, summary) } }
            if (state.history.size > 1) {
                item(key = "chart") {
                    val first = state.history.first().end.year
                    val last = state.history.last().end.year
                    val years = if (first == last) "$last" else "$first - $last"
                    val byWallet = state.walletSeries.isNotEmpty()
                    SectionCard(if (byWallet) "SỐ DƯ CÁC VÍ QUA CÁC THÁNG ($years)" else "TỔNG TÀI SẢN QUA CÁC THÁNG ($years)") {
                        WalletPicker(state.wallets, state.selectedWallets, viewModel::showTotal, viewModel::toggleWallet)
                        if (byWallet) {
                            WalletLineChart(state.walletSeries, state.history.map { it.end })
                        } else {
                            NetWorthStackedChart(state.history)
                            ChartLegend()
                            if (summary.invested > 0) Note("Đầu tư: tháng này theo giá hiện tại; tháng đã qua theo giá trị chốt cuối tháng (tháng chưa có số chốt: theo vốn bỏ ra).")
                        }
                    }
                }
            }
            item(key = "allocation") { SectionCard("CƠ CẤU PHÂN BỔ TÀI SẢN") { Allocation(summary) } }
            state.health?.let { item(key = "health") { SectionCard("CHỈ SỐ SỨC KHOẺ TÀI CHÍNH") { Health(it) } } }
        }
    }
}

@Composable
private fun RangeMenu(state: NetWorthUiState, onSelect: (NetWorthRange) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) {
            Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
            Text("  ${state.range.label}")
        }
        DropdownMenu(open, onDismissRequest = { open = false }) {
            NetWorthRange.entries.forEach { r -> DropdownMenuItem(text = { Text(r.label) }, onClick = { onSelect(r); open = false }) }
        }
    }
}

/** Tổng Tài Sản Ròng = Ví + Tiết kiệm + Cho vay + Đầu tư − Nợ (khớp điểm cuối của biểu đồ lịch sử). */
@Composable
private fun TotalBlock(state: NetWorthUiState, summary: PortfolioSummary) {
    val base = summary.base
    Text(Money.format(summary.total), style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold), maxLines = 1)
    state.change?.percent?.let { p ->
        val color = if (p >= 0) IncomeColor else ExpenseColor
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${if (p >= 0) "+" else "−"}${Money.percent(abs(p))}", color = color, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            Text(" tháng này", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (base.payables > 0) {
        Row {
            Text("Nợ phải trả: ", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("−${Money.format(base.payables)}", color = ExpenseColor)
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        Bar(IncomeColor, "Tổng tài sản: ", Money.compact(summary.totalAssets))
        Bar(ExpenseColor, "Tổng nợ: ", if (base.payables > 0) "−${Money.compact(base.payables)}" else "0")
    }
    if (summary.invested > 0) {
        Note("Trong đó đầu tư theo giá hiện tại: ${Money.format(summary.invested)}")
    }
}

@Composable
private fun Bar(color: Color, label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(4.dp).height(20.dp).background(color, MaterialTheme.shapes.extraSmall))
        Text("  $label", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold))
    }
}

@Composable
private fun ChartLegend() {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally)) {
        Dot(WALLET_COLOR, "Ví"); Dot(SAVING_COLOR, "Tiết kiệm"); Dot(INVEST_COLOR, "Đầu tư"); Dot(DEBT_COLOR, "Cho vay")
    }
}

@Composable
private fun Dot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(color, CircleShape))
        Text(" $label", style = MaterialTheme.typography.labelMedium)
    }
}

/** Thanh tỷ lệ các phần tài sản dương + chú thích % • số gọn. */
@Composable
private fun Allocation(summary: PortfolioSummary) {
    val slices = summary.slices
    val total = slices.sumOf { it.value }.coerceAtLeast(1)
    Canvas(Modifier.fillMaxWidth().height(12.dp)) {
        var x = 0f
        slices.forEach { s ->
            val w = size.width * s.value / total
            drawRoundRect(colorOf(s.group), Offset(x, 0f), Size((w - 3f).coerceAtLeast(1f), size.height),
                CornerRadius(size.height / 2))
            x += w
        }
    }
    slices.chunked(2).forEach { row ->
        Row(Modifier.fillMaxWidth()) {
            row.forEach { s ->
                Column(Modifier.weight(1f)) {
                    Dot(colorOf(s.group), s.group.label)
                    Text("${Money.percent(s.value * 100.0 / total)} • ${Money.compact(s.value)}", style = MaterialTheme.typography.titleSmall)
                }
            }
            if (row.size == 1) Box(Modifier.weight(1f))
        }
    }
}

private fun colorOf(group: AllocationGroup): Color = when (group) {
    AllocationGroup.WALLETS -> WALLET_COLOR
    AllocationGroup.SAVINGS -> SAVING_COLOR
    AllocationGroup.RECEIVABLES -> DEBT_COLOR
    AllocationGroup.STOCK -> Color(0xFFE5485F)
    AllocationGroup.GOLD -> INVEST_COLOR
    AllocationGroup.CRYPTO -> Color(0xFFF97316)
}

@Composable
private fun Health(h: FinancialHealth) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Metric("Tỷ lệ nợ / Tài sản", h.debtRatioPercent?.let(Money::percent) ?: "—", h.debtStatus, (h.debtRatioPercent ?: 0.0) < 30, Modifier.weight(1f))
        Metric("Quỹ khẩn cấp", h.emergencyMonths?.let { "~${Money.percent(it).dropLast(1).removeSuffix(",0")} tháng" } ?: "—",
            h.emergencyStatus, (h.emergencyMonths ?: 0.0) >= FinancialHealth.EMERGENCY_MIN_MONTHS, Modifier.weight(1f))
    }
    Note("Quỹ khẩn cấp = (ví + tiết kiệm) ÷ chi tiêu trung bình mỗi tháng; mục tiêu ${FinancialHealth.EMERGENCY_TARGET_MONTHS} tháng.")
}

@Composable
private fun Metric(title: String, value: String, status: String?, good: Boolean, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        status?.let {
            val color = if (good) IncomeColor else WarningColor
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).background(color, CircleShape))
                Text("  $it", color = color, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun Note(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
