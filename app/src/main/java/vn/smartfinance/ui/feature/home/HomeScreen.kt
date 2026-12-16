package vn.smartfinance.ui.feature.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.finance.DayGroup
import vn.smartfinance.domain.finance.PeriodPreset
import vn.smartfinance.ui.components.TransactionRow
import vn.smartfinance.ui.components.dayLabel
import vn.smartfinance.ui.theme.ExpenseColor
import vn.smartfinance.ui.theme.IncomeColor

/** Điều hướng ra khỏi tab Tổng quan. */
data class HomeActions(
    val openWallets: () -> Unit,
    val openSavings: () -> Unit,
    val openDebtBook: () -> Unit,
    val addTransaction: () -> Unit,
    val editTransaction: (Long) -> Unit,
    val openReview: () -> Unit,
)

@Composable
fun HomeScreen(actions: HomeActions, viewModel: HomeViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showFilter by remember { mutableStateOf(false) }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = actions.addTransaction) { Icon(Icons.Filled.Add, contentDescription = "Thêm giao dịch") }
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 88.dp)) {
            item { NetWorthHeader(state, actions) }
            item { AiQuickEntryBar() }
            if (state.pendingCount > 0 && !state.filter.pendingOnly) {
                item { PendingBanner(state.pendingCount, actions.openReview) }
            }
            item { SearchAndFilters(state, viewModel, onOpenFilter = { showFilter = true }) }
            when {
                state.loading -> item { Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) { CircularProgressIndicator() } }
                state.days.isEmpty() -> item { EmptyState(hasFilter = state.filter.activeCount > 0 || state.filter.query.isNotBlank()) }
                else -> state.days.forEach { day -> dayItems(day, state, actions.editTransaction) }
            }
        }
    }
    if (showFilter) {
        HomeFilterDialog(state = state, onApply = viewModel::applyFilter, onDismiss = { showFilter = false })
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.dayItems(day: DayGroup, state: HomeUiState, onEdit: (Long) -> Unit) {
    item(key = "day-${day.date}") { DayHeader(day) }
    items(day.items, key = { it.id }) { tx ->
        TransactionRow(tx, state.categoriesById[tx.categoryId], state.accounts[tx.walletId]) { onEdit(tx.id) }
    }
}

@Composable
private fun NetWorthHeader(state: HomeUiState, actions: HomeActions) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Tổng Tài Sản Ròng", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(Money.format(state.netWorth.total), style = MaterialTheme.typography.headlineMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SubCard("💳 Ví thanh toán", Money.compact(state.netWorth.wallets), null, Modifier.weight(1f), actions.openWallets)
                SubCard("🐷 Tiết kiệm", Money.compact(state.netWorth.savings), null, Modifier.weight(1f), actions.openSavings)
                if (state.debtEnabled) {
                    SubCard(
                        "🤝 Sổ nợ",
                        "+" + Money.compact(state.debt.receivable),
                        "−" + Money.compact(state.debt.payable),
                        Modifier.weight(1f),
                        actions.openDebtBook,
                    )
                }
            }
        }
    }
}

@Composable
private fun SubCard(title: String, value: String, secondary: String?, modifier: Modifier, onClick: () -> Unit) {
    Card(modifier = modifier.clickable(onClick = onClick)) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, maxLines = 2)
            if (secondary == null) {
                Text(value, style = MaterialTheme.typography.titleMedium)
            } else {
                Text(value, style = MaterialTheme.typography.titleSmall, color = IncomeColor)
                Text(secondary, style = MaterialTheme.typography.titleSmall, color = ExpenseColor)
            }
        }
    }
}

@Composable
private fun PendingBanner(count: Int, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f)),
    ) {
        Text("⏳ $count giao dịch chờ bổ sung ghi chú — bấm để duyệt nhanh", Modifier.padding(12.dp))
    }
}

@Composable
private fun SearchAndFilters(state: HomeUiState, viewModel: HomeViewModel, onOpenFilter: () -> Unit) {
    Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = state.filter.query,
            onValueChange = viewModel::setQuery,
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            placeholder = { Text("Tìm ghi chú, danh mục, đối tượng, sự kiện") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        )
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                val count = state.filter.activeCount
                FilterChip(selected = count > 0, onClick = onOpenFilter, label = { Text(if (count > 0) "Bộ lọc ($count)" else "Bộ lọc") })
            }
            items(PeriodPreset.entries) { period ->
                FilterChip(selected = state.filter.period == period, onClick = { viewModel.setPeriod(period) }, label = { Text(period.label()) })
            }
        }
        if (state.filter.activeCount > 0) {
            TextButton(onClick = viewModel::clearFilters, modifier = Modifier.padding(horizontal = 8.dp)) { Text("Xoá bộ lọc") }
        }
    }
}

@Composable
private fun DayHeader(day: DayGroup) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(dayLabel(day.date), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        if (day.income != 0L) Text("+" + Money.compact(day.income), color = IncomeColor, style = MaterialTheme.typography.labelLarge)
        if (day.expense != 0L) {
            Text("  " + Money.compact(day.expense), color = ExpenseColor, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun EmptyState(hasFilter: Boolean) {
    Text(
        if (hasFilter) "Không có giao dịch khớp bộ lọc." else "Chưa có giao dịch trong khoảng này. Bấm + để thêm.",
        modifier = Modifier.fillMaxWidth().padding(32.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

fun PeriodPreset.label(): String = when (this) {
    PeriodPreset.THIS_MONTH -> "Tháng này"
    PeriodPreset.LAST_MONTH -> "Tháng trước"
    PeriodPreset.LAST_3_MONTHS -> "3 tháng"
    PeriodPreset.THIS_YEAR -> "Năm nay"
    PeriodPreset.ALL -> "Tất cả"
}
