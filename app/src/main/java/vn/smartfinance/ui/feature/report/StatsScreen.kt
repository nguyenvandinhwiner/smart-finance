package vn.smartfinance.ui.feature.report

import android.app.DatePickerDialog
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.finance.DateRange
import vn.smartfinance.domain.finance.MonthExtreme
import vn.smartfinance.domain.finance.PeriodTotals
import vn.smartfinance.domain.finance.StatsPeriod
import vn.smartfinance.ui.components.BackTopBar
import vn.smartfinance.ui.components.ChoiceChips
import vn.smartfinance.ui.components.SectionCard
import vn.smartfinance.ui.components.SliceTransactionsDialog
import vn.smartfinance.ui.theme.ExpenseColor
import vn.smartfinance.ui.theme.IncomeColor
import java.time.LocalDate

/** "Thống Kê Thu - Chi" theo mẫu `giao dien/`: bảng mốc thời gian, kỷ lục, nguồn thu theo khoảng đã chọn. */
@Composable
fun StatsScreen(onBack: () -> Unit, onEditTransaction: (Long) -> Unit, viewModel: StatsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val detail by viewModel.detail.collectAsStateWithLifecycle()
    detail?.let { SliceTransactionsDialog(it, onEditTransaction, viewModel::closeDetail) }
    val context = LocalContext.current
    Scaffold(
        topBar = {
            BackTopBar("Thống Kê Thu - Chi", "Báo cáo", onBack) {
                OutlinedButton(onClick = { pickRange(context, viewModel::setCustom) }, modifier = Modifier.padding(end = 8.dp)) {
                    Icon(Icons.Outlined.DateRange, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(" Tuỳ chọn")
                }
            }
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item(key = "tabs") {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    ChoiceChips(PERIODS + listOfNotNull((StatsPeriod.CUSTOM to customLabel(state.selection.custom)).takeIf { state.selection.custom != null }),
                        state.selection.period, viewModel::select)
                }
            }
            item(key = "pie") {
                val colors = GroupColors(state.expenseShares, state.milestones)
                SectionCard("CƠ CẤU CHI TIÊU (${rangeLabel(state.range)})") {
                    ExpensePie(state.expenseShares, colors) { viewModel.openShare(it, rangeLabel(state.range)) }
                }
            }
            item(key = "milestone-pies") {
                SectionCard("SO SÁNH CHI TIÊU QUA CÁC MỐC") {
                    MilestonePies(state.milestones, GroupColors(state.expenseShares, state.milestones)) { share, m -> viewModel.openShare(share, m.label, m) }
                }
            }
            item(key = "income-pie") {
                val colors = GroupColors(state.incomeShares, state.incomeMilestones)
                SectionCard("THỐNG KÊ THU NHẬP (${rangeLabel(state.range)})") {
                    ExpensePie(state.incomeShares, colors, income = true) { viewModel.openShare(it, rangeLabel(state.range), income = true) }
                }
            }
            item(key = "income-milestone-pies") {
                SectionCard("SO SÁNH THU NHẬP QUA CÁC MỐC") {
                    MilestonePies(state.incomeMilestones, GroupColors(state.incomeShares, state.incomeMilestones), income = true) { share, m ->
                        viewModel.openShare(share, m.label, m, income = true)
                    }
                }
            }
            if (state.rows.isNotEmpty()) {
                item(key = "table") { SectionCard("BẢNG TỔNG HỢP CÁC MỐC THỜI GIAN") { SummaryTable(state.rows) } }
            }
            item(key = "milestones") { SectionCard("KỶ LỤC & ĐIỂM ĐÁNG CHÚ Ý (${rangeLabel(state.range)})") { Milestones(state) } }
            item(key = "sources") {
                SectionCard("NGUỒN THU NHẬP (${rangeLabel(state.range)})") {
                    if (state.sources.isEmpty()) Dim("Chưa có thu nhập trong khoảng này.")
                    state.sources.forEach { s ->
                        Row(Modifier.fillMaxWidth()) {
                            Text(s.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                            Text("${Money.compact(s.amount)} (${Money.percent(s.percent)})", style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryTable(rows: List<PeriodTotals>) {
    Column {
        TableRow("Mốc thời gian", "Thu nhập", "Chi tiêu", "Tiết kiệm", header = true)
        rows.forEach { r ->
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            val saving = (if (r.saving >= 0) "+" else "") + Money.compact(r.saving) + (r.savingRate?.let { "\n(${Money.percent(it)})" } ?: "")
            TableRow(r.label, "+" + Money.compact(r.income), "−" + Money.compact(r.expense), saving)
        }
    }
}

@Composable
private fun TableRow(label: String, income: String, expense: String, saving: String, header: Boolean = false) {
    val style = if (header) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodyMedium
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1.4f), style = style)
        Text(income, Modifier.weight(1f), style = style, color = if (header) MaterialTheme.colorScheme.onSurface else IncomeColor, textAlign = TextAlign.End)
        Text(expense, Modifier.weight(1f), style = style, color = if (header) MaterialTheme.colorScheme.onSurface else ExpenseColor, textAlign = TextAlign.End)
        Text(saving, Modifier.weight(1.2f), style = style, color = if (header) MaterialTheme.colorScheme.onSurface else IncomeColor, textAlign = TextAlign.End)
    }
}

@Composable
private fun Milestones(state: StatsUiState) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        state.highestIncome?.let { Milestone("⭐", "Tháng thu nhập cao nhất: ${monthOf(it)} (+${Money.compact(it.amount)})", it.topGroups.joinToString(" + ")) }
        state.highestExpense?.let { Milestone("🔥", "Tháng chi nhiều nhất: ${monthOf(it)} (−${Money.compact(it.amount)})", it.topGroups.joinToString(", ")) }
        state.totals?.let { t ->
            Milestone("🎯", "Tỷ lệ tiết kiệm: ${t.savingRate?.let(Money::percent) ?: "—"}",
                "Thu ${Money.compact(t.income)} − chi ${Money.compact(t.expense)} = ${Money.compact(t.saving)}")
        }
        if (state.receivables > 0) Milestone("🤝", "Đang cho vay chưa thu hồi: ${Money.compact(state.receivables)}", "Xem chi tiết ở Sổ Nợ & Cho Vay")
        if (state.highestIncome == null && state.highestExpense == null) Dim("Chưa có giao dịch trong khoảng này.")
    }
}

@Composable
private fun Milestone(icon: String, title: String, subtitle: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(icon, style = MaterialTheme.typography.titleMedium)
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
            if (subtitle.isNotBlank()) Dim(subtitle)
        }
    }
}

@Composable
private fun Dim(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

private fun monthOf(m: MonthExtreme) = "%02d/%d".format(m.month.monthValue, m.month.year)

private fun date(d: LocalDate) = "${d.dayOfMonth}/${d.monthValue}/${d.year}"

private fun rangeLabel(range: DateRange?): String = range?.let { "${date(it.from)} – ${date(it.toExclusive.minusDays(1))}" } ?: ""

private fun customLabel(range: DateRange?): String = range?.let { "${date(it.from)} – ${date(it.toExclusive.minusDays(1))}" } ?: "Tuỳ chọn"

/** Chọn ngày bắt đầu rồi ngày kết thúc bằng hộp thoại hệ thống (DatePicker Material 3 còn experimental). */
private fun pickRange(context: Context, onPicked: (LocalDate, LocalDate) -> Unit) {
    val today = LocalDate.now()
    fun pick(title: String, initial: LocalDate, then: (LocalDate) -> Unit) =
        DatePickerDialog(context, { _, y, m, d -> then(LocalDate.of(y, m + 1, d)) }, initial.year, initial.monthValue - 1, initial.dayOfMonth)
            .apply { setTitle(title) }.show()
    pick("Từ ngày", today.withDayOfMonth(1)) { from -> pick("Đến ngày", today) { to -> onPicked(from, to) } }
}

private val PERIODS = listOf(
    StatsPeriod.THIS_MONTH to "Tháng này", StatsPeriod.THIS_QUARTER to "Quý này",
    StatsPeriod.THIS_YEAR to "Năm nay", StatsPeriod.ALL to "Tất cả",
)
