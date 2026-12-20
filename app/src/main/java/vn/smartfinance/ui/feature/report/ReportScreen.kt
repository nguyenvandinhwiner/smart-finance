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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.finance.FlowTimeline
import vn.smartfinance.domain.finance.ReportGranularity
import vn.smartfinance.domain.finance.TimelineScale
import vn.smartfinance.ui.components.ChoiceChips
import vn.smartfinance.ui.components.SectionCard
import vn.smartfinance.ui.components.TransactionRow
import vn.smartfinance.ui.components.dayLabel

@Composable
fun ReportScreen(onEditTransaction: (Long) -> Unit, openStats: () -> Unit, viewModel: ReportViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val p = state.params
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item(key = "header") {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Báo cáo", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = openStats) { Text("Thống kê Thu – Chi  ›") }
                }
                ChoiceChips(listOf(ReportMode.MONTH to "Theo tháng", ReportMode.YEAR to "Theo năm"), p.mode, viewModel::setMode)
            }
        }
        state.error?.let { item(key = "error") { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp)) } }
        if (p.mode == ReportMode.MONTH) {
            item(key = "month-nav") {
                PeriodSwitcher("Tháng ${p.month.monthValue}/${p.month.year}", "tháng") { viewModel.shiftMonth(it.toLong()) }
            }
            monthItems(state, viewModel, onEditTransaction)
        } else {
            item(key = "year-nav") { PeriodSwitcher("Năm ${p.year}", "năm", viewModel::shiftYear) }
            yearItems(state, viewModel)
        }
    }
}

/** ‹ Tiêu đề kỳ › — nút có mô tả cho trình đọc màn hình. */
@Composable
private fun PeriodSwitcher(title: String, unit: String, onShift: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { onShift(-1) }, modifier = Modifier.semantics { contentDescription = "$unit trước" }) { Text("‹") }
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f),
            textAlign = TextAlign.Center)
        TextButton(onClick = { onShift(1) }, modifier = Modifier.semantics { contentDescription = "$unit sau" }) { Text("›") }
    }
}

private fun LazyListScope.monthItems(state: ReportUiState, viewModel: ReportViewModel, onEdit: (Long) -> Unit) {
    val report = state.monthReport ?: return
    item(key = "summary") { SectionCard("Tổng kết tháng") { MonthSummary(report) } }
    item(key = "timeline") {
        SectionCard("Thu và chi theo thời gian") {
            ChoiceChips(TIMELINE_SCALES, state.params.timelineScale, viewModel::setTimelineScale)
            ChoiceChips(CHART_STYLES, state.params.chartStyle, viewModel::setChartStyle)
            IncomeExpenseChart(state.timeline, state.params.chartStyle)
        }
    }
    item(key = "spend-share") {
        SectionCard("Chi vào đâu") {
            if (report.expenseByCategory.isEmpty()) EmptyText() else CategoryShareList(report.expenseByCategory, report.previousSamePeriodExpense != null)
        }
    }
    if (report.incomeByCategory.isNotEmpty()) {
        item(key = "income-share") { SectionCard("Nguồn thu") { CategoryShareList(report.incomeByCategory, report.previousSamePeriodExpense != null) } }
    }
    if (report.expense > 0) {
        item(key = "weekday") { SectionCard("Chi theo thứ trong tuần") { WeekdayBars(report.weekdayExpense) } }
        item(key = "wallets") {
            SectionCard("Chi theo ví") {
                LabelTotalList(report.walletExpense) { state.accounts[it.key.toLongOrNull()]?.name ?: "Ví đã xoá" }
            }
        }
    }
    if (report.eventExpense.isNotEmpty()) {
        item(key = "events") { SectionCard("Chi theo sự kiện") { LabelTotalList(report.eventExpense) { it.key } } }
    }
    heatmapItems(state, viewModel, onEdit)
    if (report.largestExpenses.isNotEmpty()) {
        item(key = "largest-title") { SectionTitle("Khoản chi lớn nhất tháng") }
        items(report.largestExpenses, key = { "big-${it.id}" }) { tx ->
            TransactionRow(tx, state.categories[tx.categoryId], state.accounts[tx.walletId]) { onEdit(tx.id) }
        }
    }
}

private fun LazyListScope.yearItems(state: ReportUiState, viewModel: ReportViewModel) {
    val p = state.params
    state.forecast?.let { f -> item(key = "forecast") { SectionCard("Dự báo chi tiêu cuối năm") { ForecastGauge(f) } } }
    state.cashflow?.let { report ->
        item(key = "cashflow") {
            SectionCard("Thu và chi theo ${granularityName(p.cashGranularity)}") {
                ChoiceChips(GRANULARITIES, p.cashGranularity, viewModel::setCashGranularity)
                ChoiceChips(CHART_STYLES, p.chartStyle, viewModel::setChartStyle)
                IncomeExpenseChart(FlowTimeline.fromCashflow(report), p.chartStyle)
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
            SectionCard("Lịch sử tài sản ròng") {
                ChoiceChips(
                    listOf(ReportGranularity.MONTH to "Theo tháng", ReportGranularity.YEAR to "Theo năm"),
                    p.netWorthGranularity, viewModel::setNetWorthGranularity,
                )
                Text("Ví + Tiết kiệm + Cho vay + Đầu tư − Nợ. Đầu tư các kỳ đã qua theo giá trị chốt cuối tháng (chưa có số chốt: theo vốn).",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                NetWorthLineChart(state.netWorth)
            }
        }
    }
}

private fun LazyListScope.heatmapItems(state: ReportUiState, viewModel: ReportViewModel, onEdit: (Long) -> Unit) {
    val heatmap = state.heatmap ?: return
    item(key = "heatmap") {
        SectionCard("Lịch chi tiêu") {
            Text("Ngày chi nhiều nhất: ${Money.compact(heatmap.maxSpent)}. Chạm một ngày để xem giao dịch.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            SpendingHeatmapCalendar(heatmap, state.params.selectedDay, viewModel::selectDay)
        }
    }
    val day = state.params.selectedDay ?: return
    item(key = "day-title") {
        val spent = heatmap.days.firstOrNull { it.date == day }?.spent ?: 0
        SectionTitle("${dayLabel(day)}, chi ${Money.format(spent)}")
    }
    if (state.dayTransactions.isEmpty()) item(key = "day-empty") { EmptyText("Không có giao dịch trong ngày") }
    items(state.dayTransactions, key = { "tx-${it.id}" }) { tx ->
        TransactionRow(tx, state.categories[tx.categoryId], state.accounts[tx.walletId]) { onEdit(tx.id) }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp))
}

@Composable
private fun EmptyText(text: String = "Chưa có chi tiêu trong khoảng này") {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp))
}

private val TIMELINE_SCALES = listOf(TimelineScale.DAY to "Theo ngày", TimelineScale.WEEK to "Theo tuần", TimelineScale.MONTH to "12 tháng")

private val CHART_STYLES = listOf(ChartStyle.BAR to "Biểu đồ cột", ChartStyle.LINE to "Biểu đồ đường")

private val GRANULARITIES = listOf(ReportGranularity.MONTH to "Tháng", ReportGranularity.QUARTER to "Quý", ReportGranularity.YEAR to "Năm")

private fun granularityName(g: ReportGranularity) = when (g) {
    ReportGranularity.MONTH -> "tháng"
    ReportGranularity.QUARTER -> "quý"
    ReportGranularity.YEAR -> "năm"
}
