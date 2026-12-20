package vn.smartfinance.ui.feature.aisettings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.smartfinance.domain.ai.AiMode
import vn.smartfinance.domain.ai.AiProviderId
import vn.smartfinance.ui.components.BackTopBar
import vn.smartfinance.ui.theme.ExpenseColor
import vn.smartfinance.ui.theme.IncomeColor

private val MODES = listOf(
    AiMode.AUTO to ("Tự động / Offline" to "Gemini (miễn phí) trước, rồi Claude; chưa có key, mất mạng hay hết lượt ⇒ xử lý Offline trên máy"),
    AiMode.GEMINI to ("Google Gemini API" to "Ưu tiên Gemini, lỗi thì thử Claude rồi Offline"),
    AiMode.CLAUDE to ("Claude API" to "Ưu tiên Claude, lỗi thì thử Gemini rồi Offline"),
)

private val GUIDES = mapOf(
    AiProviderId.GEMINI to "Lấy key miễn phí: mở aistudio.google.com → đăng nhập Google → \"Get API key\" → \"Create API key\" → sao chép và dán vào đây. Gói miễn phí giới hạn số lượt mỗi phút/ngày; khi hết lượt app tự dùng Offline.",
    AiProviderId.CLAUDE to "Tạo key tại console.anthropic.com → Settings → API Keys (tính phí theo lượt dùng). Model mặc định claude-haiku-4-5, đổi được trong mục Nâng cao.",
)

@Composable
fun AiSettingsScreen(onBack: () -> Unit, viewModel: AiSettingsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(state.message) {
        state.message?.let { snackbar.showSnackbar(it); viewModel.consumeMessage() }
    }
    Scaffold(topBar = { BackTopBar("Trợ lý AI", "Cài Đặt", onBack) }, snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Nhà cung cấp AI", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 16.dp, top = 16.dp))
            MODES.forEach { (mode, texts) ->
                ListItem(
                    headlineContent = { Text(texts.first) },
                    supportingContent = { Text(texts.second) },
                    leadingContent = { RadioButton(selected = state.settings.mode == mode, onClick = null) },
                    modifier = Modifier.clickable { viewModel.setMode(mode) },
                )
            }
            AiSettingsViewModel.CLOUD.forEach { provider -> ProviderCard(provider, state, viewModel) }
            Text(
                "🔒 Trước khi gửi lên Gemini/Claude, app che số tài khoản, số thẻ, số dư, mã giao dịch, SĐT, email và tên người quen. " +
                    "API Key được mã hoá bằng Android Keystore, chỉ dùng trong header khi gọi API.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
    }
}

@Composable
private fun ProviderCard(provider: AiProviderId, state: AiSettingsUiState, viewModel: AiSettingsViewModel) {
    val config = state.settings.of(provider) ?: return
    val draft = state.drafts[provider] ?: ProviderDraft()
    var advanced by rememberSaveable(provider) { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(provider.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                StatusText(config.hasKey, state.tests[provider] ?: TestStatus.Idle)
            }
            Text(GUIDES[provider].orEmpty(), style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(
                value = draft.apiKey,
                onValueChange = { v -> viewModel.editDraft(provider) { it.copy(apiKey = v) } },
                label = { Text("API Key") },
                placeholder = { Text(if (config.hasKey) "Đã lưu — dán key mới để thay" else "Dán API Key vào đây") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { viewModel.saveKey(provider) }, enabled = draft.apiKey.isNotBlank()) { Text("Lưu key") }
                OutlinedButton(onClick = { viewModel.test(provider) }, enabled = config.hasKey) { Text("Kiểm tra kết nối") }
                if (config.hasKey) TextButton(onClick = { viewModel.clearKey(provider) }) { Text("Xoá") }
            }
            TextButton(onClick = { advanced = !advanced }) { Text(if (advanced) "Ẩn nâng cao" else "Nâng cao: Base URL / Proxy, model") }
            if (advanced) AdvancedFields(provider, draft, viewModel)
        }
    }
}

@Composable
private fun AdvancedFields(provider: AiProviderId, draft: ProviderDraft, viewModel: AiSettingsViewModel) {
    val field: @Composable (String, String, (String) -> ProviderDraft) -> Unit = { label, value, update ->
        OutlinedTextField(
            value = value,
            onValueChange = { v -> viewModel.editDraft(provider) { update(v) } },
            label = { Text(label) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    field("Custom Base URL (để trống = mặc định)", draft.baseUrl) { draft.copy(baseUrl = it) }
    field("Model nhanh (phân loại, tách câu)", draft.fastModel) { draft.copy(fastModel = it) }
    field("Model phân tích (nhận xét chi tiêu)", draft.smartModel) { draft.copy(smartModel = it) }
    OutlinedButton(onClick = { viewModel.saveAdvanced(provider) }) { Text("Lưu cấu hình") }
}

@Composable
private fun StatusText(hasKey: Boolean, test: TestStatus) {
    val (text, color) = when {
        !hasKey -> "Chưa có key" to MaterialTheme.colorScheme.onSurfaceVariant
        test is TestStatus.Running -> "Đang kiểm tra…" to MaterialTheme.colorScheme.onSurfaceVariant
        test is TestStatus.Ready -> "✓ Sẵn sàng" to IncomeColor
        test is TestStatus.Failed -> "✗ ${test.message}" to ExpenseColor
        else -> "Đã lưu key" to MaterialTheme.colorScheme.primary
    }
    Text(text, color = color, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(start = 8.dp))
}
