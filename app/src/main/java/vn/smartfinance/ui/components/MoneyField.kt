package vn.smartfinance.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import vn.smartfinance.core.common.Money

/**
 * Ô nhập số tiền dùng chung: bàn phím số + hàng nút nhập nhanh.
 * - Gõ "5" ⇒ chạm 5.000 / 50.000 / 500.000 / 5.000.000 (xem [Money.quickAmounts]).
 * - Nút "000", "nghìn", "triệu", "tỷ" nối vào số đang gõ ("1,5" + triệu = 1,5tr).
 * Bên dưới luôn hiện số đã hiểu (= 1.500.000 ₫) để người dùng kiểm tra.
 */
@Composable
fun MoneyField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    large: Boolean = false,
    placeholder: String = "vd 50k, 1,5tr, 120000",
    allowZero: Boolean = false,
) {
    val parsed = if (allowZero) Money.parseSigned(value) else Money.parse(value)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        OutlinedTextField(
            value = value,
            onValueChange = { if (it.length <= MAX_INPUT) onChange(it) },
            label = { Text(label) },
            placeholder = { Text(placeholder) },
            singleLine = true,
            textStyle = if (large) TextStyle(fontSize = 28.sp) else MaterialTheme.typography.bodyLarge,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            supportingText = {
                when {
                    value.isBlank() -> Text("Gõ số rồi chạm gợi ý, hoặc thêm nghìn/triệu")
                    parsed == null -> Text("Không đọc được số tiền", color = MaterialTheme.colorScheme.error)
                    else -> Text("= ${Money.format(parsed)}")
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        QuickAmountChips(value, onChange)
    }
}

/** Hàng 1: số gợi ý (nhãn gọn 5k · 50k · 500k · 5tr); hàng 2: nối đơn vị. Cuộn ngang nếu máy hẹp. */
@Composable
private fun QuickAmountChips(value: String, onChange: (String) -> Unit) {
    val text = value.trim()
    val quick = Money.quickAmounts(text)
    val units = if (text.lastOrNull()?.isDigit() == true) UNITS else emptyList()
    if (quick.isNotEmpty()) {
        ChipLine(quick.map { Money.compact(it) to it.toString() }, onChange)
    }
    if (units.isNotEmpty()) {
        ChipLine(units.map { (label, suffix) -> label to text + suffix }, onChange)
    }
}

@Composable
private fun ChipLine(chips: List<Pair<String, String>>, onChange: (String) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        chips.forEach { (label, result) -> SuggestionChip(onClick = { onChange(result) }, label = { Text(label) }) }
    }
}

/** Nhãn nút ⇒ phần nối vào chuỗi đang gõ (Money.parse hiểu k/tr/tỷ). */
private val UNITS = listOf("000" to "000", "nghìn" to "k", "triệu" to "tr", "tỷ" to "tỷ")
private const val MAX_INPUT = 40
