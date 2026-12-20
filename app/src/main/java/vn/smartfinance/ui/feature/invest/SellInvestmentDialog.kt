package vn.smartfinance.ui.feature.invest

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.finance.InvestmentTrading
import vn.smartfinance.domain.finance.PortfolioCalculator
import vn.smartfinance.domain.model.AssetClass
import vn.smartfinance.domain.model.Investment
import vn.smartfinance.ui.components.ChoiceChips
import vn.smartfinance.ui.components.MoneyField
import vn.smartfinance.ui.feature.wallet.AccountItem
import vn.smartfinance.ui.feature.wallet.NO_SOURCE
import vn.smartfinance.ui.feature.wallet.SourceWalletChips
import vn.smartfinance.ui.theme.ExpenseColor
import vn.smartfinance.ui.theme.IncomeColor

/** Nhập ở hộp Bán: số lượng (hoặc toàn bộ), giá bán (đồng/1 đơn vị; USDT: tỉ giá; coin khác: giá USDT), ví nhận. */
data class SellInput(val quantity: String, val all: Boolean, val price: String, val walletId: Long?)

/** Coin khác USDT bán ra USDT; còn lại (chứng khoán, vàng, USDT) bán lấy tiền đồng về ví. */
fun sellsToUsdt(investment: Investment): Boolean = investment.assetClass == AssetClass.CRYPTO && !InvestmentTrading.isUsdt(investment)

@Composable
fun SellInvestmentDialog(investment: Investment, wallets: List<AccountItem>, onConfirm: (SellInput) -> Unit, onDismiss: () -> Unit) {
    val toUsdt = sellsToUsdt(investment)
    val usdt = InvestmentTrading.isUsdt(investment)
    var input by remember(investment.id) {
        val price = if (!toUsdt && investment.unitPrice > 0) investment.unitPrice.toString() else ""
        mutableStateOf(SellInput("", all = true, price = price, walletId = wallets.firstOrNull()?.account?.id))
    }
    val qty = if (input.all) investment.quantityMicros else PortfolioCalculator.parseQuantity(input.quantity)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (usdt) "Bán USDT về ví" else "Bán ${investment.name}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Đang có ${PortfolioCalculator.formatQuantity(investment.quantityMicros, grouped = true)} ${unit(investment)}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                ChoiceChips(listOf(true to "Bán toàn bộ", false to "Một phần"), input.all) { input = input.copy(all = it) }
                if (!input.all) Decimal("Số lượng bán", input.quantity) { input = input.copy(quantity = it) }
                when {
                    toUsdt -> Decimal("Giá bán / 1 ${investment.name} (USDT)", input.price) { input = input.copy(price = it) }
                    usdt -> MoneyField(input.price, { input = input.copy(price = it) }, "Tỉ giá (đồng / 1 USDT)", placeholder = "vd 26k, 25800")
                    else -> MoneyField(input.price, { input = input.copy(price = it) }, "Giá bán / 1 ${investment.assetClass.unitLabel}")
                }
                if (!toUsdt) {
                    Text("Tiền về ví", style = MaterialTheme.typography.labelLarge)
                    SourceWalletChips(wallets, input.walletId ?: NO_SOURCE, allowNone = false) { input = input.copy(walletId = it) }
                }
                Preview(investment, qty, input.price, toUsdt)
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(input) }) { Text("Bán") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } },
    )
}

/** "Nhận về …" và lãi/lỗ ước tính theo giá vốn bình quân. */
@Composable
private fun Preview(investment: Investment, qty: Long?, priceText: String, toUsdt: Boolean) {
    if (qty == null || qty <= 0 || qty > investment.quantityMicros) return
    if (toUsdt) {
        val price = PortfolioCalculator.parseQuantity(priceText) ?: return
        val got = InvestmentTrading.multiplyMicros(qty, price) ?: return
        Text("Nhận ${PortfolioCalculator.formatQuantity(got, grouped = true)} USDT vào mục USDT", style = MaterialTheme.typography.bodyMedium)
        return
    }
    val price = Money.parse(priceText) ?: return
    val proceeds = PortfolioCalculator.marketValue(qty, price)
    val profit = proceeds - InvestmentTrading.costOf(investment, qty)
    Text("Nhận về ${Money.format(proceeds)}", style = MaterialTheme.typography.bodyMedium)
    if (investment.costBasis > 0) {
        Text("Lãi/lỗ: ${Money.format(profit, signed = true)}", color = if (profit >= 0) IncomeColor else ExpenseColor,
            style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun Decimal(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value, { if (it.length <= MAX_INPUT) onChange(it) }, label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )
}

private fun unit(investment: Investment) = if (investment.assetClass == AssetClass.CRYPTO) investment.name else investment.assetClass.unitLabel

private const val MAX_INPUT = 30
