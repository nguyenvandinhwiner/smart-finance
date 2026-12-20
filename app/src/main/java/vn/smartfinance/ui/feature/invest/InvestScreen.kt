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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.Instant
import java.time.format.DateTimeFormatter
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.finance.Holding
import vn.smartfinance.domain.finance.InvestmentTrading
import vn.smartfinance.domain.finance.PortfolioCalculator
import vn.smartfinance.domain.finance.PortfolioSummary
import vn.smartfinance.domain.finance.ProfitSummary
import vn.smartfinance.domain.finance.SavingMaturity
import vn.smartfinance.domain.market.MarketSymbols
import vn.smartfinance.domain.model.AssetClass
import vn.smartfinance.ui.components.BackTopBar
import vn.smartfinance.ui.components.SectionCard
import vn.smartfinance.ui.components.appZone
import vn.smartfinance.ui.feature.wallet.AccountItem
import vn.smartfinance.ui.theme.ExpenseColor
import vn.smartfinance.ui.theme.IncomeColor

/** Danh mục đầu tư: Tổng Tài Sản Ròng Toàn Diện, biểu đồ phân bổ, 4 lớp tài sản (Bước 7). */
@Composable
fun InvestScreen(
    onBack: (() -> Unit)?,
    openFire: (() -> Unit)? = null,
    openSavings: () -> Unit = {},
    viewModel: InvestViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(state.message) {
        state.message?.let { Toast.makeText(context, it, Toast.LENGTH_SHORT).show(); viewModel.consumeMessage() }
    }
    Scaffold(topBar = { BackTopBar("Đầu Tư", "Cài đặt", onBack) }) { padding ->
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
            openFire?.let { open ->
                item(key = "fire") {
                    OutlinedButton(onClick = open, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        Text("Lộ trình Tự do Tài chính (FIRE)  ›")
                    }
                }
            }
            item(key = "prices") { PriceBar(summary, state.refreshing, viewModel::refreshNow) }
            item(key = "allocation") { SectionCard("Phân bổ tài sản") { AllocationDonut(summary.slices) } }
            items(AssetClass.entries, key = { it.name }) { cls ->
                val holdings = summary.holdings.filter { it.investment.assetClass == cls }
                if (cls == AssetClass.SAVING) {
                    SavingsCard(state.savings, holdings, openSavings, onOpen = { viewModel.edit(it.investment) })
                } else {
                    AssetClassCard(cls, holdings, onAdd = { viewModel.add(cls) }, onOpen = { viewModel.edit(it.investment) },
                        onSell = { viewModel.startSell(it.investment) })
                }
            }
            item(key = "hint") {
                Text(
                    "Mua chứng khoán, vàng, USDT được trừ tiền ở ví bạn chọn; coin khác mua/bán qua USDT, bán USDT (nhập tỉ giá) để " +
                        "tiền về ví. Tiết kiệm là các sổ ở màn Tiết Kiệm (cùng số với màn chính).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }
    }
    state.editing?.let { inv ->
        InvestmentEditorDialog(
            inv, state.wallets, onSave = viewModel::save, onDelete = viewModel::startDelete, onDismiss = viewModel::closeEditor,
            usdt = state.summary?.holdings?.map { it.investment }?.firstOrNull(InvestmentTrading::isUsdt), onBuyWithUsdt = viewModel::buyWithUsdt,
        )
    }
    state.selling?.let { inv -> SellInvestmentDialog(inv, state.wallets, onConfirm = viewModel::sell, onDismiss = viewModel::closeSell) }
    state.deleting?.let { inv ->
        val value = state.summary?.holdings?.firstOrNull { it.investment.id == inv.id }?.value ?: inv.costBasis
        DeleteInvestmentDialog(inv, value, state.wallets, onConfirm = viewModel::delete, onDismiss = viewModel::closeDelete)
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
            summary.profit.takeIf { it.cost > 0 }?.let { ProfitLine("Lãi/lỗ đầu tư", it) }
        }
    }
}

@Composable
private fun AssetClassCard(cls: AssetClass, holdings: List<Holding>, onAdd: () -> Unit, onOpen: (Holding) -> Unit, onSell: (Holding) -> Unit) {
    SectionCard("${cls.label} · ${Money.compact(holdings.sumOf { it.value })}") {
        ProfitSummary.of(holdings).takeIf { it.cost > 0 }?.let { ProfitLine("Lãi/lỗ ${cls.label}", it) }
        holdings.forEach { HoldingRow(it, onOpen, onSell) }
        TextButton(onClick = onAdd) { Text("+ Thêm ${cls.label.lowercase()}") }
    }
}

/** Tiết kiệm = các sổ ở màn Tiết Kiệm (cùng số với ô Tiết Kiệm ở màn chính); khoản cũ còn sót (nếu có) vẫn hiện để sửa. */
@Composable
private fun SavingsCard(savings: List<AccountItem>, legacy: List<Holding>, openSavings: () -> Unit, onOpen: (Holding) -> Unit) {
    val total = savings.sumOf { it.balance } + legacy.sumOf { it.value }
    val now = remember { System.currentTimeMillis() }
    val profits = savings.associate { it.account.id to SavingMaturity.accruedProfit(it.account, it.balance, now, appZone) }
    SectionCard("${AssetClass.SAVING.label} · ${Money.compact(total)}") {
        (profits.values.filterNotNull() + ProfitSummary.of(legacy)).reduce(ProfitSummary::plus)
            .takeIf { it.cost > 0 }?.let { ProfitLine("Lãi ${AssetClass.SAVING.label} (đến nay)", it) }
        savings.forEach { item ->
            Row(Modifier.fillMaxWidth().clickable(onClick = openSavings).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(item.account.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                    val rate = item.account.interestRateBps?.let { "${PortfolioCalculator.formatQuantity(it * 10_000L)}%/năm" }
                    val term = item.account.termMonths?.let { "$it tháng" }
                    listOfNotNull(rate, term).takeIf { it.isNotEmpty() }?.let {
                        Text(it.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(Money.format(item.balance), style = MaterialTheme.typography.bodyLarge)
                    profits[item.account.id]?.let { ProfitText(it) } ?: Hint("chưa có lãi suất/kỳ hạn")
                }
            }
        }
        legacy.forEach { HoldingRow(it, onOpen, onSell = null) }
        TextButton(onClick = openSavings) { Text(if (savings.isEmpty()) "+ Gửi tiết kiệm (trừ tiền từ ví)" else "Gửi thêm / Rút / Mở sổ mới  ›") }
    }
}

@Composable
private fun HoldingRow(holding: Holding, onOpen: (Holding) -> Unit, onSell: ((Holding) -> Unit)?) {
    val inv = holding.investment
    Row(Modifier.fillMaxWidth().clickable { onOpen(holding) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(inv.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
            Text(detail(holding), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(Money.format(holding.value), style = MaterialTheme.typography.bodyLarge)
            if (holding.hasProfit) ProfitText(ProfitSummary(holding.profit, inv.costBasis))
            else if (inv.assetClass.isMarket && inv.unitPrice > 0) Hint("chưa có giá vốn")
        }
        if (onSell != null && inv.assetClass.isMarket && inv.quantityMicros > 0) {
            TextButton(onClick = { onSell(holding) }) { Text(if (InvestmentTrading.isUsdt(inv)) "Bán về ví" else "Bán") }
        }
    }
}

@Composable
private fun PriceBar(summary: PortfolioSummary, refreshing: Boolean, onRefresh: () -> Unit) {
    val tracked = summary.holdings.map { it.investment }.filter { MarketSymbols.of(it) != null }
    if (tracked.isEmpty()) return
    val latest = tracked.mapNotNull { it.priceAt }.maxOrNull()
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "Giá cổ phiếu & crypto tự cập nhật" + (latest?.let { " · ${timeText(it)}" } ?: ""),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        if (refreshing) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        else TextButton(onClick = onRefresh) { Text("Cập nhật giá") }
    }
}

private val TIME = DateTimeFormatter.ofPattern("HH:mm dd/MM")

private fun timeText(epochMillis: Long): String = Instant.ofEpochMilli(epochMillis).atZone(appZone).format(TIME)

private fun detail(holding: Holding): String {
    val inv = holding.investment
    return if (inv.assetClass.isMarket) {
        val source = when {
            inv.unitPrice <= 0 -> " · chưa có giá, bấm Cập nhật giá hoặc nhập giá"
            inv.priceAt != null -> " · giá lúc ${timeText(inv.priceAt)}"
            inv.assetClass.hasAutoPrice -> " · giá tự nhập"
            else -> ""
        }
        val bought = PortfolioCalculator.averagePrice(inv).takeIf { it > 0 }?.let { " · mua ${Money.compact(it)}" }.orEmpty()
        "${PortfolioCalculator.formatQuantity(inv.quantityMicros, grouped = true)} ${inv.assetClass.unitLabel} × ${Money.compact(inv.unitPrice)}$bought$source"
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
private fun ProfitLine(label: String, profit: ProfitSummary) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        ProfitText(profit)
    }
}

/** "+1.250.000 ₫ (+12,5%)": xanh khi lãi, đỏ khi lỗ. */
@Composable
private fun ProfitText(profit: ProfitSummary) {
    val color = if (profit.profit >= 0) IncomeColor else ExpenseColor
    val percent = profit.percent?.let { p -> " (${if (p > 0) "+" else if (p < 0) "−" else ""}${Money.percent(kotlin.math.abs(p))})" }.orEmpty()
    Text(Money.format(profit.profit, signed = true) + percent, style = MaterialTheme.typography.bodySmall, color = color)
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
