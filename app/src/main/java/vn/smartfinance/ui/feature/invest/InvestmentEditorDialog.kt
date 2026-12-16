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
import vn.smartfinance.domain.finance.PortfolioCalculator
import vn.smartfinance.domain.model.AssetClass
import vn.smartfinance.domain.model.Investment
import vn.smartfinance.ui.components.appZone
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Ô nhập dạng chữ của một tài sản; [toInvestment] trả null kèm lý do khi chưa hợp lệ. */
private data class Draft(
    val name: String, val quantity: String, val unitPrice: String, val cost: String,
    val rate: String, val term: String, val start: String,
)

@Composable
fun InvestmentEditorDialog(
    investment: Investment,
    onSave: (Investment) -> Unit,
    onDelete: (Investment) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember(investment.id) { mutableStateOf(investment.toDraft()) }
    var error by remember(investment.id) { mutableStateOf<String?>(null) }
    val cls = investment.assetClass
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (investment.id == 0L) "Thêm ${cls.label}" else cls.label) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Field("Tên (vd ${example(cls)})", draft.name, KeyboardType.Text) { draft = draft.copy(name = it) }
                if (cls.isMarket) {
                    Field("Số lượng (${cls.unitLabel})", draft.quantity, KeyboardType.Decimal) { draft = draft.copy(quantity = it) }
                    Field("Giá hiện tại / 1 ${cls.unitLabel} (vd 95k, 8tr5)", draft.unitPrice, KeyboardType.Text) { draft = draft.copy(unitPrice = it) }
                    Field("Tổng vốn đã bỏ ra", draft.cost, KeyboardType.Text) { draft = draft.copy(cost = it) }
                } else {
                    Field("Tiền gửi (vd 100tr)", draft.cost, KeyboardType.Text) { draft = draft.copy(cost = it) }
                    Field("Lãi suất %/năm (vd 6,5)", draft.rate, KeyboardType.Decimal) { draft = draft.copy(rate = it) }
                    Field("Kỳ hạn (tháng, 0 = không kỳ hạn)", draft.term, KeyboardType.Number) { draft = draft.copy(term = it) }
                    Field("Ngày gửi (dd/MM/yyyy)", draft.start, KeyboardType.Text) { draft = draft.copy(start = it) }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val (result, reason) = draft.toInvestment(investment)
                if (result != null) onSave(result) else error = reason
            }) { Text("Lưu") }
        },
        dismissButton = {
            if (investment.id != 0L) TextButton(onClick = { onDelete(investment) }) { Text("Xoá") }
            TextButton(onClick = onDismiss) { Text("Huỷ") }
        },
    )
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
    quantity = if (quantityMicros > 0) PortfolioCalculator.formatQuantity(quantityMicros) else "",
    unitPrice = if (unitPrice > 0) unitPrice.toString() else "",
    cost = if (costBasis > 0) costBasis.toString() else "",
    rate = if (interestRateBps > 0) PortfolioCalculator.formatQuantity(interestRateBps * BPS_TO_MICROS) else "",
    term = if (termMonths > 0) termMonths.toString() else "",
    start = Instant.ofEpochMilli(startAt).atZone(appZone).toLocalDate().format(DATE),
)

private fun Draft.toInvestment(base: Investment): Pair<Investment?, String?> {
    if (base.assetClass.isMarket) {
        val qty = PortfolioCalculator.parseQuantity(quantity)?.takeIf { it > 0 } ?: return null to "Số lượng không hợp lệ"
        val price = Money.parse(unitPrice) ?: return null to "Giá không hợp lệ"
        val cost = if (cost.isBlank()) 0L else Money.parse(cost) ?: return null to "Số vốn không hợp lệ"
        return base.copy(name = name, quantityMicros = qty, unitPrice = price, costBasis = cost) to null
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
