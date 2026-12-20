package vn.smartfinance.ui.feature.budget

import androidx.compose.material3.IconButton
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Card
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.finance.BudgetLine
import vn.smartfinance.domain.finance.BudgetOverview
import vn.smartfinance.domain.finance.BudgetPace
import vn.smartfinance.domain.finance.CategorySpend
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.ui.components.CategoryBadge
import vn.smartfinance.ui.components.CategoryPickerDialog
import java.time.YearMonth

@Composable
fun BudgetScreen(onBack: (() -> Unit)? = null, openSuggest: (() -> Unit)? = null, viewModel: BudgetViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var picking by remember { mutableStateOf(false) }
    LaunchedEffect(state.message) {
        state.message?.let { Toast.makeText(context, it, Toast.LENGTH_SHORT).show(); viewModel.consumeMessage() }
    }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { MonthHeader("Ngân Sách", state.month, viewModel::shiftMonth, onBack) }
            openSuggest?.let { open ->
                item {
                    OutlinedButton(onClick = open, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) { Text("Gợi ý hạn mức bằng AI") }
                }
            }
            state.overview?.let { overview -> budgetItems(overview, viewModel) }
        }
        ExtendedFloatingActionButton(
            onClick = { picking = true },
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            text = { Text("Ngân sách") },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }
    if (picking) {
        CategoryPickerDialog(
            categories = state.categories,
            selectedId = null,
            allowAll = true,
            accepts = { it == CategoryKind.EXPENSE },
            onPick = { id -> viewModel.openEditor(id, budgetIdOf(state.overview, id), limitOf(state.overview, id)) },
            onDismiss = { picking = false },
        )
    }
    state.editor?.let { editor ->
        val name = editor.categoryId?.let { id -> state.categories.firstOrNull { it.id == id }?.name } ?: "Tổng chi tiêu"
        BudgetEditorDialog(editor, name, viewModel)
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.budgetItems(overview: BudgetOverview, viewModel: BudgetViewModel) {
    item {
        val total = overview.total
        if (total != null) {
            TotalCard(total) { viewModel.openEditor(null, total.budgetId, total.limit) }
        } else {
            TextButton(onClick = { viewModel.openEditor(null, null, null) }, modifier = Modifier.padding(horizontal = 8.dp)) {
                Text("+ Đặt ngân sách tổng cho tháng")
            }
        }
    }
    if (overview.lines.isEmpty() && overview.total == null) {
        item { EmptyHint() }
    }
    items(overview.lines, key = { "${it.category?.id}-${it.isChild}" }) { line ->
        BudgetRow(line) { viewModel.openEditor(line.category?.id, line.budgetId, line.limit) }
    }
    if (overview.unbudgeted.isNotEmpty()) {
        item {
            Text("Chưa đặt ngân sách", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 16.dp, top = 12.dp))
        }
        items(overview.unbudgeted, key = { "u-${it.category.id}" }) { spend ->
            UnbudgetedRow(spend) { viewModel.openEditor(spend.category.id, null, null) }
        }
    }
}

@Composable
fun MonthHeader(title: String, month: YearMonth, onShift: (Long) -> Unit, onBack: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        onBack?.let { IconButton(onClick = it) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Quay lại Cài đặt") } }
        Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(start = 8.dp).weight(1f))
        TextButton(onClick = { onShift(-1) }) { Text("‹") }
        Text("Tháng ${month.monthValue}/${month.year}", style = MaterialTheme.typography.titleMedium)
        TextButton(onClick = { onShift(1) }) { Text("›") }
    }
}

@Composable
private fun TotalCard(line: BudgetLine, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp).clickable(onClick = onClick)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Tổng chi tiêu tháng", style = MaterialTheme.typography.labelLarge)
            Text(Money.format(line.spent), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold,
                color = paceColor(line.pace))
            BudgetProgressBar(ratio(line))
            StatusLine(line)
        }
    }
}

@Composable
private fun BudgetRow(line: BudgetLine, onClick: () -> Unit) {
    val category = line.category ?: return
    val start = if (line.isChild) 48.dp else 16.dp
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = start, end = 16.dp, top = 6.dp, bottom = 6.dp)) {
        CategoryBadge(category.icon, category.name, category.color, size = if (line.isChild) 30.dp else 38.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row {
                Text(category.name, fontWeight = if (line.isChild) FontWeight.Normal else FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(
                    line.limit?.let { "${Money.compact(line.spent)} / ${Money.compact(it)}" } ?: Money.compact(line.spent),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (line.limit != null) {
                BudgetProgressBar(ratio(line))
                StatusLine(line)
            } else {
                Text("Chưa đặt hạn mức cho cả nhóm — bấm để đặt", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun StatusLine(line: BudgetLine) {
    val remaining = line.remaining ?: return
    val text = when (line.pace) {
        BudgetPace.OVER -> "Vượt ${Money.format(-remaining)}"
        BudgetPace.AHEAD -> "Còn ${Money.format(remaining)} · chi nhanh hơn tiến độ tháng"
        BudgetPace.ON_TRACK -> "Còn ${Money.format(remaining)}"
    }
    Text(text, style = MaterialTheme.typography.bodySmall, color = paceColor(line.pace))
}

@Composable
private fun UnbudgetedRow(spend: CategorySpend, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        CategoryBadge(spend.category.icon, spend.category.name, spend.category.color, size = 32.dp)
        Spacer(Modifier.width(12.dp))
        Text(spend.category.name, modifier = Modifier.weight(1f))
        Text(Money.compact(spend.spent), style = MaterialTheme.typography.bodyMedium)
        Text("  + Đặt", color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun EmptyHint() {
    Text(
        "Chưa có ngân sách. Bấm \"+ Ngân sách\" để đặt hạn mức tháng cho nhóm cha hoặc danh mục con. " +
            "Mũi tên ▲ dưới thanh chỉ hôm nay đang ở đâu trong tháng: thanh vượt mũi tên nghĩa là chi nhanh hơn kế hoạch.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(16.dp),
    )
}

private fun ratio(line: BudgetLine): Float = line.limit?.takeIf { it > 0 }?.let { (line.spent.toDouble() / it).toFloat() } ?: 0f

private fun budgetIdOf(overview: BudgetOverview?, categoryId: Long?): Long? = lineOf(overview, categoryId)?.budgetId

private fun limitOf(overview: BudgetOverview?, categoryId: Long?): Long? = lineOf(overview, categoryId)?.limit

private fun lineOf(overview: BudgetOverview?, categoryId: Long?): BudgetLine? = when (categoryId) {
    null -> overview?.total
    else -> overview?.lines?.firstOrNull { it.category?.id == categoryId }
}
