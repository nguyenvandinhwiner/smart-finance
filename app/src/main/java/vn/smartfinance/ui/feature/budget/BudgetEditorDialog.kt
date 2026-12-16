package vn.smartfinance.ui.feature.budget

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.KeyboardType
import vn.smartfinance.core.common.Money

/** Đặt hạn mức tháng; gõ được "5tr", "500k", "1.500.000". */
@Composable
fun BudgetEditorDialog(editor: BudgetEditor, categoryName: String, viewModel: BudgetViewModel) {
    // Con trỏ đặt cuối số đang có để sửa tiếp được ngay.
    var field by remember { mutableStateOf(TextFieldValue(editor.amountText, TextRange(editor.amountText.length))) }
    val parsed = Money.parse(field.text)
    AlertDialog(
        onDismissRequest = viewModel::closeEditor,
        title = { Text("Ngân sách tháng: $categoryName") },
        text = {
            Column {
                OutlinedTextField(
                    value = field,
                    onValueChange = { v ->
                        if (v.text.length <= MAX_INPUT) field = v
                        viewModel.editEditor { it.copy(amountText = field.text) }
                    },
                    label = { Text("Hạn mức mỗi tháng") },
                    placeholder = { Text("vd 3tr, 500k") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                    supportingText = { parsed?.let { Text(Money.format(it)) } },
                )
                Text("Áp dụng cho mọi tháng; mũi tên dưới thanh tiến độ chỉ phần tháng đã qua.",
                    style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = { viewModel.saveEditor(parsed) }, enabled = parsed != null) { Text("Lưu") } },
        dismissButton = {
            Row {
                if (editor.budgetId != null) TextButton(onClick = viewModel::deleteEditorBudget) { Text("Xoá") }
                TextButton(onClick = viewModel::closeEditor) { Text("Huỷ") }
            }
        },
    )
}

private const val MAX_INPUT = 20
