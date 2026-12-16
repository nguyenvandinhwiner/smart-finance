package vn.smartfinance.ui.feature.aichat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.smartfinance.domain.ai.AiProviderId
import vn.smartfinance.ui.components.BackTopBar
import vn.smartfinance.ui.components.ChoiceChips
import vn.smartfinance.ui.components.rememberSpeechInput

private val SUGGESTIONS = listOf(
    "Tháng này tôi tiêu hết bao nhiêu cho công việc?",
    "Anh Toàn đang mượn tổng cộng bao nhiêu tiền?",
    "Tỷ lệ tiết kiệm 6 tháng qua của tôi là bao nhiêu?",
    "Năm nay tôi chi nhiều nhất vào đâu?",
)

/** Trợ lý Hỏi đáp trên dữ liệu cá nhân (Bước 7). */
@Composable
fun AiChatScreen(onBack: () -> Unit, viewModel: AiChatViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val list = rememberLazyListState()
    val listen = rememberSpeechInput("Hỏi về chi tiêu, thu nhập, khoản nợ…") { viewModel.ask(it) }
    LaunchedEffect(state.messages.size) { list.animateScrollToItem(state.messages.size) }
    Scaffold(topBar = { BackTopBar("Hỏi đáp AI", "Khác", onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                state = list,
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(state.messages, key = { it.id }) { Bubble(it) }
                item(key = "suggestions") {
                    if (!state.busy) {
                        ChoiceChips(SUGGESTIONS.map { it to it }, selected = "", onSelect = { viewModel.ask(it) })
                    } else {
                        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                    }
                }
            }
            OutlinedTextField(
                value = state.input,
                onValueChange = viewModel::setInput,
                placeholder = { Text("Hỏi về tiền của bạn…") },
                leadingIcon = { IconButton(onClick = listen) { Text("🎤") } },
                trailingIcon = {
                    IconButton(onClick = { viewModel.ask() }, enabled = state.input.isNotBlank() && !state.busy) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Gửi câu hỏi")
                    }
                },
                maxLines = 3,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { viewModel.ask() }),
                modifier = Modifier.fillMaxWidth().padding(12.dp),
            )
        }
    }
}

@Composable
private fun Bubble(message: ChatMessage) {
    val mine = message.fromUser
    Box(Modifier.fillMaxWidth(), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
        Column(
            Modifier.widthIn(max = 320.dp)
                .background(
                    if (mine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    RoundedCornerShape(16.dp),
                )
                .padding(12.dp),
        ) {
            Text(message.text, color = if (mine) Color.White else MaterialTheme.colorScheme.onSurfaceVariant)
            message.provider?.takeIf { message.facts.isNotEmpty() }?.let { p ->
                Text(
                    if (p == AiProviderId.LOCAL_HEURISTIC) "Tính trên máy" else "Diễn giải bởi ${p.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}
