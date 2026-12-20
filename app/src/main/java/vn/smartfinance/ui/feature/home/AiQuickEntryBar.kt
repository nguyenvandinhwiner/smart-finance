package vn.smartfinance.ui.feature.home

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.ai.ResolvedEntry
import vn.smartfinance.ui.components.rememberSpeechInput
import vn.smartfinance.ui.theme.ExpenseColor
import vn.smartfinance.ui.theme.IncomeColor

/**
 * Ô nhập AI + nút thu âm (Speech-to-Text tiếng Việt của hệ thống qua `RecognizerIntent` — không cần quyền
 * micro cho app). Kết quả nhận dạng được nối vào ô và phân tích ngay.
 */
@Composable
fun AiQuickEntryBar(viewModel: AiQuickEntryViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val listen = rememberSpeechInput("Nói các khoản chi tiêu, vd: ăn phở 45k, đổ xăng 80k", viewModel::onSpeech)
    LaunchedEffect(state.message) {
        state.message?.let { Toast.makeText(context, it, Toast.LENGTH_SHORT).show(); viewModel.consumeMessage() }
    }
    OutlinedTextField(
        value = state.text,
        onValueChange = viewModel::setText,
        placeholder = { Text("✨ VD: Mời Quyết ăn chè 28k, cho anh Toàn mượn 500k chuyển thẻ") },
        leadingIcon = {
            IconButton(onClick = listen) { Text("🎤") }
        },
        trailingIcon = {
            if (state.busy) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                IconButton(onClick = viewModel::submit, enabled = state.text.isNotBlank()) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Phân tích bằng AI")
                }
            }
        },
        maxLines = 3,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(onSend = { viewModel.submit() }),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
    )
    if (state.previewOpen) AiEntryPreviewDialog(state, viewModel)
}

/** Xem trước các khoản AI tách được; dùng chung cho ô nhập AI và nút Ghi âm ở thanh dưới. */
@Composable
fun AiEntryPreviewDialog(state: AiQuickEntryUiState, viewModel: AiQuickEntryViewModel) {
    AlertDialog(
        onDismissRequest = viewModel::dismissPreview,
        title = { Text("AI tách được ${state.entries.size} khoản") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                state.provider?.let { Text("Xử lý bởi: ${it.label}", style = MaterialTheme.typography.labelSmall) }
                LazyColumn(Modifier.heightIn(max = 400.dp)) {
                    itemsIndexed(state.entries) { index, entry ->
                        EntryRow(entry, onRemove = { viewModel.remove(index) })
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = viewModel::saveAll, enabled = !state.busy) { Text("Lưu tất cả (${state.entries.size})") }
        },
        dismissButton = { TextButton(onClick = viewModel::dismissPreview) { Text("Huỷ") } },
    )
}

@Composable
private fun EntryRow(entry: ResolvedEntry, onRemove: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                Money.format(entry.amount, signed = true),
                color = if (entry.amount > 0) IncomeColor else ExpenseColor,
                style = MaterialTheme.typography.titleSmall,
            )
            Text("${entry.categoryName} · ${entry.walletName}", style = MaterialTheme.typography.bodySmall)
            val details = listOfNotNull(entry.note, entry.personName?.let { "👤 $it" }).joinToString(" — ")
            if (details.isNotEmpty()) Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TextButton(onClick = onRemove) { Text("✕") }
    }
}
