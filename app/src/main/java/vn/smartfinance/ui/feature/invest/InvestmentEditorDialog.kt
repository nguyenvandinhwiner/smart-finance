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
import vn.smartfinance.domain.market.MarketSymbols
import vn.smartfinance.domain.model.AssetClass
import vn.smartfinance.domain.model.Investment
import vn.smartfinance.ui.components.ChoiceChips
import vn.smartfinance.ui.components.MoneyField
import vn.smartfinance.ui.components.appZone
import vn.smartfinance.ui.feature.wallet.AccountItem
import vn.smartfinance.ui.feature.wallet.NO_SOURCE
import vn.smartfinance.ui.feature.wallet.SourceWalletChips
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Ô nhập dạng chữ của một tài sản; [toInvestment] trả null kèm lý do khi chưa hợp lệ. */
private data class Draft(
    val name: String, val symbol: String, val quantity: String, val unitPrice: String, val cost: String,
    val rate: String, val term: String, val start: String, val usdtPrice: String = "",
)

@Composable
fun InvestmentEditorDialog(
    investment: Investment,
    wallets: List<AccountItem>,
    onSave: (Investment, fundingWalletId: Long?) -> Unit,
    onDelete: (Investment) -> Unit,
    onDismiss: () -> Unit,
    usdt: Investment? = null,
    onBuyWithUsdt: (coin: Investment, quantityMicros: Long, priceUsdtMicros: Long) -> Unit = { _, _, _ -> },
) {
    var draft by remember(investment.id) { mutableStateOf(investment.toDraft()) }
    var error by remember(investment.id) { mutableStateOf<String?>(null) }
    // Chỉ khi thêm mới: chọn ví trả tiền mua (mặc định ví đầu tiên), hoặc "Không trừ" nếu tài sản đã có từ trước.
    var funding by remember(investment.id) { mutableStateOf(wallets.firstOrNull()?.account?.id ?: NO_SOURCE) }
    val cls = investment.assetClass
    val buying = investment.id == 0L && cls.isMarket
    // Mua coin (không phải USDT): mặc định trừ USDT đang giữ, giá nhập bằng USDT (D79).
    var payUsdt by remember(investment.id) { mutableStateOf(true) }
    val viaUsdt = buying && cls == AssetClass.CRYPTO && !InvestmentTrading.isUsdt(investment.copy(name = draft.name, symbol = draft.symbol.trim().ifEmpty { null }))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (investment.id == 0L) "Thêm ${cls.label}" else cls.label) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Field("Tên (vd ${example(cls)})", draft.name, KeyboardType.Text) { draft = draft.copy(name = it) }
                if (cls.isMarket) {
                    if (cls.hasAutoPrice) {
                        Field("Mã để tự lấy giá (vd ${example(cls)}; trống = dùng Tên)", draft.symbol, KeyboardType.Text) { draft = draft.copy(symbol = it) }
                    }
                    val qtyHint = if (cls == AssetClass.CRYPTO) "số thực dương, vd 0,0025" else "vd 100"
                    Field("Số lượng ${cls.unitLabel} ($qtyHint)", draft.quantity, KeyboardType.Decimal) { draft = draft.copy(quantity = it) }
                    if (viaUsdt) UsdtPicker(usdt, payUsdt) { payUsdt = it }
                    if (viaUsdt && payUsdt) {
                        Field("Giá mua / 1 coin (USDT, vd 97123,5)", draft.usdtPrice, KeyboardType.Decimal) { draft = draft.copy(usdtPrice = it) }
                        UsdtCost(draft, usdt)
                    } else MoneyField(draft.cost, { draft = draft.copy(cost = it) }, "Giá mua / 1 ${cls.unitLabel} (trống = giá hiện tại)", placeholder = "vd 45k, 2,5 tỷ")
                    val priceHint = if (cls.hasAutoPrice) " — trống = tự lấy" else ""
                    if (!(viaUsdt && payUsdt)) {
                        MoneyField(draft.unitPrice, { draft = draft.copy(unitPrice = it) }, "Giá hiện tại / 1 ${cls.unitLabel}$priceHint", placeholder = "vd 95k, 8tr5")
                    }
                    if (investment.id == 0L) {
                        Text(
                            "Đã có mã này thì số lượng được cộng vào khoản cũ, giá mua tính bình quân.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (buying && !viaUsdt) FundingPicker(draft, cls, wallets, funding) { funding = it }
                } else {
                    MoneyField(draft.cost, { draft = draft.copy(cost = it) }, "Tiền gửi")
                    Field("Lãi suất %/năm (vd 6,5)", draft.rate, KeyboardType.Decimal) { draft = draft.copy(rate = it) }
                    Field("Kỳ hạn (tháng, 0 = không kỳ hạn)", draft.term, KeyboardType.Number) { draft = draft.copy(term = it) }
                    Field("Ngày gửi (dd/MM/yyyy)", draft.start, KeyboardType.Text) { draft = draft.copy(start = it) }
                }
                if (investment.id != 0L) {
                    Text(
                        "Sửa chỉ đổi thông tin khoản này, số dư ví giữ nguyên. Xoá thì chọn hoàn tiền về ví hay không.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (viaUsdt && payUsdt) {
                    val qty = PortfolioCalculator.parseQuantity(draft.quantity)?.takeIf { it > 0 }
                    val price = PortfolioCalculator.parseQuantity(draft.usdtPrice)?.takeIf { it > 0 }
                    val code = draft.symbol.trim().takeIf(String::isNotEmpty)
                    error = when {
                        draft.name.isBlank() -> "Nhập tên coin"
                        qty == null -> "Số lượng phải là số dương (vd 0,5)"
                        price == null -> "Nhập giá mua bằng USDT"
                        else -> null
                    }
                    if (qty != null && price != null && draft.name.isNotBlank()) onBuyWithUsdt(investment.copy(name = draft.name.trim(), symbol = code), qty, price)
                    return@TextButton
                }
                val (result, reason) = draft.toInvestment(investment)
                if (result != null) onSave(result, funding.takeIf { buying && !viaUsdt && it != NO_SOURCE }) else error = reason
            }) { Text("Lưu") }
        },
        dismissButton = {
            if (investment.id != 0L) TextButton(onClick = { onDelete(investment) }) { Text("Xoá") }
            TextButton(onClick = onDismiss) { Text("Huỷ") }
        },
    )
}

/** "Trừ tiền từ": ví trả tiền mua + số tiền ước tính (số lượng × giá mua, trống giá mua thì × giá hiện tại). */
@Composable
private fun FundingPicker(draft: Draft, cls: AssetClass, wallets: List<AccountItem>, selected: Long, onSelect: (Long) -> Unit) {
    Text("Trừ tiền mua từ", style = MaterialTheme.typography.labelLarge)
    SourceWalletChips(wallets, selected, allowNone = true, onSelect = onSelect)
    val qty = PortfolioCalculator.parseQuantity(draft.quantity)
    val price = Money.parse(draft.cost) ?: Money.parse(draft.unitPrice)
    val total = if (qty != null && price != null) PortfolioCalculator.marketValue(qty, price) else null
    val text = when {
        selected == NO_SOURCE -> "Không trừ ví nào (${cls.label.lowercase()} đã có từ trước)."
        total != null && total > 0 -> "Sẽ trừ ${Money.format(total)}."
        else -> "Số tiền trừ = số lượng × giá mua (trống giá mua thì lấy giá hiện tại)."
    }
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Nguồn tiền mua coin: USDT đang giữ, hoặc coin đã có từ trước (không trừ gì). */
@Composable
private fun UsdtPicker(usdt: Investment?, payUsdt: Boolean, onSelect: (Boolean) -> Unit) {
    Text("Trừ tiền mua từ", style = MaterialTheme.typography.labelLarge)
    val held = usdt?.let { PortfolioCalculator.formatQuantity(it.quantityMicros, grouped = true) } ?: "0"
    ChoiceChips(listOf(true to "USDT · còn $held", false to "Không trừ (đã có từ trước)"), payUsdt, onSelect)
}

@Composable
private fun UsdtCost(draft: Draft, usdt: Investment?) {
    val qty = PortfolioCalculator.parseQuantity(draft.quantity)
    val price = PortfolioCalculator.parseQuantity(draft.usdtPrice)
    val spent = if (qty != null && price != null) InvestmentTrading.multiplyMicros(qty, price) else null
    val text = when {
        usdt == null -> "Chưa có USDT — hãy thêm Crypto tên USDT (trừ tiền ví) trước."
        spent == null || spent <= 0 -> "Số USDT trừ = số lượng × giá mua."
        spent > usdt.quantityMicros -> "Cần ${PortfolioCalculator.formatQuantity(spent, grouped = true)} USDT — không đủ."
        else -> "Sẽ trừ ${PortfolioCalculator.formatQuantity(spent, grouped = true)} USDT."
    }
    val color = if (usdt == null || (spent != null && spent > usdt.quantityMicros)) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    Text(text, style = MaterialTheme.typography.bodySmall, color = color)
}

@Composable
private fun Field(label: String, value: String, type: KeyboardType, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { if (it.length <= MAX_INPUT) onChange(it) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = type),
    )
}

private fun example(cls: AssetClass) = when (cls) {
    AssetClass.STOCK -> "FPT"
    AssetClass.SAVING -> "Sổ VCB 12 tháng"
    AssetClass.GOLD -> "Vàng SJC"
    AssetClass.CRYPTO -> "BTC"
}

private val DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy")

private fun Investment.toDraft() = Draft(
    name = name,
    symbol = symbol.orEmpty(),
    quantity = if (quantityMicros > 0) PortfolioCalculator.formatQuantity(quantityMicros) else "",
    // Giá tự cập nhật thì để trống: người dùng không sửa ⇒ app tiếp tục tự lấy.
    unitPrice = if (unitPrice > 0 && priceAt == null) unitPrice.toString() else "",
    // Chứng khoán/Vàng/Crypto: ô nhập là giá mua bình quân / 1 đơn vị; Tiết kiệm: tiền gốc.
    cost = (if (assetClass.isMarket) PortfolioCalculator.averagePrice(this) else costBasis).takeIf { it > 0 }?.toString().orEmpty(),
    rate = if (interestRateBps > 0) PortfolioCalculator.formatQuantity(interestRateBps * BPS_TO_MICROS) else "",
    term = if (termMonths > 0) termMonths.toString() else "",
    start = Instant.ofEpochMilli(startAt).atZone(appZone).toLocalDate().format(DATE),
)

private fun Draft.toInvestment(base: Investment): Pair<Investment?, String?> {
    if (base.assetClass.isMarket) {
        val qty = PortfolioCalculator.parseQuantity(quantity) ?: return null to "Số lượng phải là số dương (vd 0,5 hoặc 0.0025)"
        if (qty <= 0) return null to "Số lượng phải lớn hơn 0 (nhỏ nhất 0,000001)"
        val code = symbol.trim().takeIf(String::isNotEmpty)
        val auto = base.assetClass.hasAutoPrice && MarketSymbols.of(base.copy(name = name, symbol = code)) != null
        val manual = if (unitPrice.isBlank()) null else Money.parse(unitPrice) ?: return null to "Giá không hợp lệ"
        if (manual == null && !auto) return null to "Nhập giá, hoặc mã hợp lệ để app tự lấy giá"
        val buyPrice = if (cost.isBlank()) 0L else Money.parse(cost) ?: return null to "Giá mua không hợp lệ"
        val totalCost = PortfolioCalculator.marketValue(qty, buyPrice).takeIf { it <= Money.MAX_AMOUNT }
            ?: return null to "Tổng tiền mua quá lớn"
        val price = manual ?: base.unitPrice
        val priceAt = if (manual != null) null else base.priceAt
        return base.copy(name = name, symbol = code, quantityMicros = qty, unitPrice = price, priceAt = priceAt, costBasis = totalCost) to null
    }
    val principal = Money.parse(cost) ?: return null to "Số tiền gửi không hợp lệ"
    val bps = if (rate.isBlank()) 0 else PortfolioCalculator.parseQuantity(rate)?.let { (it / BPS_TO_MICROS).toInt() }
        ?: return null to "Lãi suất không hợp lệ"
    val months = if (term.isBlank()) 0 else term.trim().toIntOrNull() ?: return null to "Kỳ hạn không hợp lệ"
    val date = runCatching { LocalDate.parse(start.trim(), DATE) }.getOrNull() ?: return null to "Ngày gửi dạng dd/MM/yyyy"
    val startAt = date.atStartOfDay(appZone).toInstant().toEpochMilli()
    return base.copy(name = name, costBasis = principal, interestRateBps = bps, termMonths = months, startAt = startAt) to null
}

private const val MAX_INPUT = 60
/** 1 điểm cơ bản = 0,01% ⇒ 1 bps = 10_000 micro-đơn vị của "phần trăm". */
private const val BPS_TO_MICROS = 10_000L
