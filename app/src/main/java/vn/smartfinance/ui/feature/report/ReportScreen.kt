package vn.smartfinance.ui.feature.report

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.finance.ReportGranularity
import vn.smartfinance.ui.components.ChoiceChips
import vn.smartfinance.ui.components.SectionCard
import vn.smartfinance.ui.components.TransactionRow
import vn.smartfinance.ui.components.dayLabel

@Composable
fun ReportScreen(onEditTransaction: (Long) -> Unit, viewModel: ReportViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val p = state.params
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item(key = "header") {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Báo Cáo", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(start = 8.dp).weight(1f))
                TextButton(onClick = { viewModel.shiftYear(-1) }) { Text("‹") }
                Text("Năm ${p.year}", style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = { viewModel.shiftYear(1) }) { Text("›") }
            }
        }
        state.error?.let { item(key = "error") { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp)) } }
        state.forecast?.let { f -> item(key = "forecast") { SectionCard("Dự báo chi tiêu cuối năm") { ForecastGauge(f) } } }
        heatmapItems(state, viewModel, onEditTransaction)
        state.cashflow?.let { report ->
            item(key = "cashflow") {
                SectionCard("Thu – Chi theo ${granularityName(p.cashGranularity)}") {
                    ChoiceChips(GRANULARITIES, p.cashGranularity, viewModel::setCashGranularity)
                    IncomeExpenseBars(report)
                }
            }
            item(key = "categories") {
                SectionCard("Xu hướng danh mục chi") {
                    ChoiceChips(listOf(true to "Nhóm cha", false to "Danh mục con"), p.byParent, viewModel::setByParent)
                    if (report.categories.isEmpty()) EmptyText() else CategoryTrendBars(report)
                }
            }
        }
        if (state.netWorth.isNotEmpty()) {
            item(key = "networth") {
                SectionCard("Lịch sử Tài Sản Ròng") {
                    ChoiceChips(
                        listOf(ReportGranularity.MONTH to "Theo tháng", ReportGranularity.YEAR to "Theo năm"),
                        p.netWorthGranularity, viewModel::setNetWorthGranularity,
                    )
                    NetWorthLineChart(state.netWorth)
                }
            }
        }
    }
}

private fun LazyListScope.heatmapItems(state: ReportUiState, viewModel: ReportViewModel, onEdit: (Long) -> Unit) {
    val heatmap = state.heatmap ?: return
    item(key = "heatmap") {
        SectionCard("Lịch chi tiêu") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { viewModel.shiftHeatMonth(-1) }) { Text("‹") }
                Text("Tháng ${heatmap.month.monthValue}/${heatmap.month.year}", modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall)
                Text("Cao nhất ${Money.compact(heatmap.maxSpent)}/ngày", style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { viewModel.shiftHeatMonth(1) }) { Text("›") }
            }
            SpendingHeatmapCalendar(heatmap, state.params.selectedDay, viewModel::selectDay)
        }
    }
    val day = state.params.selectedDay ?: return
    item(key = "day-title") {
        val spent = heatmap.days.firstOrNull { it.date == day }?.spent ?: 0
        Text("${dayLabel(day)} · chi ${Money.format(spent)}", style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(horizontal = 16.dp))
    }
    if (state.dayTransactions.isEmpty()) item(key = "day-empty") { EmptyText("Không có giao dịch trong ngày") }
    items(state.dayTransactions, key = { "tx-${it.id}" }) { tx ->
        TransactionRow(tx, state.categories[tx.categoryId], state.accounts[tx.walletId]) { onEdit(tx.id) }
    }
}

@Composable
private fun EmptyText(text: String = "Chưa có chi tiêu trong khoảng này") {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp))
}

private val GRANULARITIES = listOf(ReportGranularity.MONTH to "Tháng", ReportGranularity.QUARTER to "Quý", ReportGranularity.YEAR to "Năm")

private fun granularityName(g: ReportGranularity) = when (g) {
    ReportGranularity.MONTH -> "tháng"
    ReportGranularity.QUARTER -> "quý"
    ReportGranularity.YEAR -> "năm"
}
