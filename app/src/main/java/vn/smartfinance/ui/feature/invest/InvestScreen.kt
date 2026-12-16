package vn.smartfinance.ui.feature.invest

import android.widget.Toast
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.finance.Holding
import vn.smartfinance.domain.finance.PortfolioCalculator
import vn.smartfinance.domain.finance.PortfolioSummary
import vn.smartfinance.domain.model.AssetClass
import vn.smartfinance.ui.components.BackTopBar
import vn.smartfinance.ui.components.SectionCard
import vn.smartfinance.ui.theme.ExpenseColor
import vn.smartfinance.ui.theme.IncomeColor

/** Danh mục đầu tư: Tổng Tài Sản Ròng Toàn Diện, biểu đồ phân bổ, 4 lớp tài sản (Bước 7). */
@Composable
fun InvestScreen(onBack: () -> Unit, viewModel: InvestViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(state.message) {
        state.message?.let { Toast.makeText(context, it, Toast.LENGTH_SHORT).show(); viewModel.consumeMessage() }
    }
    Scaffold(topBar = { BackTopBar("Đầu Tư", "Khác", onBack) }) { padding ->
        // Chờ dữ liệu xong mới dựng danh sách: chèn thẻ đầu sau khi đã vẽ sẽ làm LazyColumn giữ vị trí cũ (mất thẻ Tổng).
        val summary = state.summary ?: return@Scaffold Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "total") { TotalCard(summary) }
            item(key = "allocation") { SectionCard("Phân bổ tài sản") { AllocationDonut(summary.slices) } }
            items(AssetClass.entries, key = { it.name }) { cls ->
                AssetClassCard(cls, summary.holdings.filter { it.investment.assetClass == cls },
                    onAdd = { viewModel.add(cls) }, onOpen = { viewModel.edit(it.investment) })
            }
            item(key = "hint") {
                Text(
                    "Giá chứng khoán, vàng, crypto do bạn tự cập nhật (bấm vào tài sản để sửa giá). Tiết kiệm tự cộng lãi theo ngày.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }
    }
    state.editing?.let { inv ->
        InvestmentEditorDialog(inv, onSave = viewModel::save, onDelete = viewModel::delete, onDismiss = viewModel::closeEditor)
    }
}

@Composable
private fun TotalCard(summary: PortfolioSummary) {
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Tổng Tài Sản Ròng Toàn Diện", style = MaterialTheme.typography.labelLarge)
            Text(Money.format(summary.total), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            Line("Ví + Tiết Kiệm + Sổ Nợ", summary.base.total)
            Line("Danh mục đầu tư", summary.invested)
            if (summary.holdings.isNotEmpty()) ProfitLine("Lãi/lỗ đầu tư", summary.invested - summary.costBasis)
        }
    }
}

@Composable
private fun AssetClassCard(cls: AssetClass, holdings: List<Holding>, onAdd: () -> Unit, onOpen: (Holding) -> Unit) {
    SectionCard("${cls.label} · ${Money.compact(holdings.sumOf { it.value })}") {
        holdings.forEach { HoldingRow(it, onOpen) }
        TextButton(onClick = onAdd) { Text("+ Thêm ${cls.label.lowercase()}") }
    }
}

@Composable
private fun HoldingRow(holding: Holding, onOpen: (Holding) -> Unit) {
    val inv = holding.investment
    Row(Modifier.fillMaxWidth().clickable { onOpen(holding) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(inv.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
            Text(detail(holding), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(Money.format(holding.value), style = MaterialTheme.typography.bodyLarge)
            if (inv.costBasis > 0) ProfitText(holding.profit)
        }
    }
}

private fun detail(holding: Holding): String {
    val inv = holding.investment
    return if (inv.assetClass.isMarket) {
        "${PortfolioCalculator.formatQuantity(inv.quantityMicros, grouped = true)} ${inv.assetClass.unitLabel} × ${Money.compact(inv.unitPrice)}"
    } else {
        val rate = PortfolioCalculator.formatQuantity(inv.interestRateBps * 10_000L)
        "Gốc ${Money.compact(inv.costBasis)} · $rate%/năm" + if (inv.termMonths > 0) " · ${inv.termMonths} tháng" else ""
    }
}

@Composable
private fun Line(label: String, value: Long) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(Money.format(value), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ProfitLine(label: String, value: Long) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        ProfitText(value)
    }
}

@Composable
private fun ProfitText(value: Long) {
    val percentColor = if (value >= 0) IncomeColor else ExpenseColor
    Text(Money.format(value, signed = true), style = MaterialTheme.typography.bodySmall, color = percentColor)
}
