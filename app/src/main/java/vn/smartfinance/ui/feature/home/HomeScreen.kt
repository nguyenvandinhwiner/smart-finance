package vn.smartfinance.ui.feature.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.finance.DayGroup
import vn.smartfinance.domain.finance.PeriodPreset
import vn.smartfinance.domain.finance.TransactionSort
import vn.smartfinance.domain.model.Account
import vn.smartfinance.ui.components.SinglePickerDialog
import vn.smartfinance.ui.components.SliceTransactionsDialog
import vn.smartfinance.ui.components.TransactionRow
import vn.smartfinance.ui.components.dayLabel
import vn.smartfinance.ui.theme.ExpenseColor
import vn.smartfinance.ui.theme.IncomeColor

/** Điều hướng ra khỏi tab Ví (Tổng quan); nút + nằm ở thanh tab dưới. */
data class HomeActions(
    val openWallets: () -> Unit,
    val openSavings: () -> Unit,
    val openDebtBook: () -> Unit,
    val openBudget: () -> Unit,
    val openReport: () -> Unit,
    val editTransaction: (Long) -> Unit,
    val openReview: () -> Unit,
    val openNetWorth: () -> Unit,
    val openInvest: () -> Unit,
)

@Composable
fun HomeScreen(
    actions: HomeActions,
    viewModel: HomeViewModel = hiltViewModel(),
    dashboardViewModel: HomeDashboardViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val dashboard by dashboardViewModel.state.collectAsStateWithLifecycle()
    val sliceDetail by dashboardViewModel.detail.collectAsStateWithLifecycle()
    sliceDetail?.let { SliceTransactionsDialog(it, actions.editTransaction, dashboardViewModel::closeDetail) }
    var showFilter by remember { mutableStateOf(false) }
    var showSort by remember { mutableStateOf(false) }
    var showWalletPicker by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    Scaffold(floatingActionButton = { ScrollToTopButton(listState) }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), state = listState, contentPadding = PaddingValues(bottom = 88.dp)) {
            item { DashboardHeader(dashboard, state.pendingCount, dashboardViewModel::toggleTheme, actions.openReview) }
            if (dashboard.maturedSavings.isNotEmpty()) item { MaturedSavingsCard(dashboard.maturedSavings, actions.openSavings) }
            item { NetWorthOverviewCard(state, dashboard, actions, onPickWallet = { showWalletPicker = true }) }
            item { MonthSpendingCard(dashboard, actions.openReport, dashboardViewModel::openSlice) }
            item { BudgetUsedCard(dashboard.budget, actions.openBudget) }
            item { AiQuickEntryBar() }
            if (state.pendingCount > 0 && !state.filter.pendingOnly) {
                item { PendingBanner(state.pendingCount, actions.openReview) }
            }
            item { SearchAndFilters(state, viewModel, onOpenFilter = { showFilter = true }, onOpenSort = { showSort = true }) }
            when {
                state.loading -> item { Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) { CircularProgressIndicator() } }
                state.isEmpty -> item { EmptyState(hasFilter = state.filter.activeCount > 0 || state.filter.query.isNotBlank()) }
                state.filter.sort.byTime -> state.days.forEach { day -> dayItems(day, state, actions.editTransaction) }
                else -> rankedItems(state, actions.editTransaction)
            }
        }
    }
    if (showFilter) {
        HomeFilterDialog(state = state, onApply = viewModel::applyFilter, onDismiss = { showFilter = false })
    }
    if (showSort) {
        SinglePickerDialog(
            title = "Sắp xếp giao dịch",
            options = TransactionSort.entries,
            selected = state.filter.sort,
            label = { it.label() },
            onPick = viewModel::setSort,
            onDismiss = { showSort = false },
        )
    }
    if (showWalletPicker) {
        SinglePickerDialog<Account?>(
            title = "Hiển thị ở ô Ví",
            options = listOf<Account?>(null) + state.walletChoices,
            selected = state.selectedWallet,
            label = { it?.name ?: "Tất cả ví" },
            onPick = { viewModel.selectWallet(it?.id) },
            onDismiss = { showWalletPicker = false },
        )
    }
}

/** Hiện khi đã cuộn qua phần thẻ tổng quan; bấm cuộn mượt về đầu trang. */
@Composable
private fun ScrollToTopButton(listState: LazyListState) {
    val visible by remember { derivedStateOf { listState.firstVisibleItemIndex > SCROLL_TOP_THRESHOLD } }
    val scope = rememberCoroutineScope()
    AnimatedVisibility(visible, enter = fadeIn() + scaleIn(), exit = fadeOut() + scaleOut()) {
        SmallFloatingActionButton(
            onClick = { scope.launch { listState.animateScrollToItem(0) } },
        ) {
            Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Lên đầu trang")
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.rankedItems(state: HomeUiState, onEdit: (Long) -> Unit) {
    item(key = "ranked-header") {
        Text(
            "${state.ranked.size} giao dịch · ${state.filter.sort.label()}",
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
        )
    }
    items(state.ranked, key = { it.id }) { tx ->
        TransactionRow(tx, state.categoriesById[tx.categoryId], state.accounts[tx.walletId], tx.id in state.withImages, showDate = true) {
            onEdit(tx.id)
        }
    }
}

private const val SCROLL_TOP_THRESHOLD = 4

private fun androidx.compose.foundation.lazy.LazyListScope.dayItems(day: DayGroup, state: HomeUiState, onEdit: (Long) -> Unit) {
    item(key = "day-${day.date}") { DayHeader(day) }
    items(day.items, key = { it.id }) { tx ->
        TransactionRow(tx, state.categoriesById[tx.categoryId], state.accounts[tx.walletId], tx.id in state.withImages) { onEdit(tx.id) }
    }
}

@Composable
private fun PendingBanner(count: Int, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f)),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("$count giao dịch đang chờ ghi chú", style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.secondary, modifier = Modifier.weight(1f))
            Text("Duyệt nhanh", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
        }
    }
}

/** Nhắc sổ tiết kiệm đã đáo hạn; bấm mở màn Tiết Kiệm (tự hiện hộp tất toán / gửi tiếp kỳ mới). */
@Composable
private fun MaturedSavingsCard(names: List<String>, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f)),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (names.size == 1) "Sổ \"${names.first()}\" đã đáo hạn" else "${names.size} sổ tiết kiệm đã đáo hạn",
                    style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.tertiary,
                )
                Text("Cập nhật lãi suất, kỳ hạn mới hoặc tất toán", style = MaterialTheme.typography.bodySmall)
            }
            Text("Xử lý", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.tertiary)
        }
    }
}

@Composable
private fun SearchAndFilters(state: HomeUiState, viewModel: HomeViewModel, onOpenFilter: () -> Unit, onOpenSort: () -> Unit) {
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
            item {
                val sort = state.filter.sort
                FilterChip(
                    selected = sort != TransactionSort.NEWEST,
                    onClick = onOpenSort,
                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    label = { Text(sort.label()) },
                )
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

fun TransactionSort.label(): String = when (this) {
    TransactionSort.NEWEST -> "Mới nhất"
    TransactionSort.OLDEST -> "Cũ nhất"
    TransactionSort.AMOUNT_DESC -> "Số tiền lớn nhất"
    TransactionSort.AMOUNT_ASC -> "Số tiền nhỏ nhất"
}

fun PeriodPreset.label(): String = when (this) {
    PeriodPreset.THIS_MONTH -> "Tháng này"
    PeriodPreset.LAST_MONTH -> "Tháng trước"
    PeriodPreset.LAST_3_MONTHS -> "3 tháng"
    PeriodPreset.THIS_YEAR -> "Năm nay"
    PeriodPreset.ALL -> "Tất cả"
}
