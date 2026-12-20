package vn.smartfinance.ui.feature.suggest

import android.widget.Toast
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
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.ai.AiProviderId
import vn.smartfinance.domain.ai.advice.AdviceInput
import vn.smartfinance.domain.finance.BudgetSuggestion
import vn.smartfinance.domain.finance.CategorySuggestion
import vn.smartfinance.domain.usecase.AdviceOutcome
import vn.smartfinance.ui.components.BackTopBar
import vn.smartfinance.ui.components.SectionCard
import vn.smartfinance.ui.components.toAiMessage

/** Gợi ý danh mục cha–con & ngân sách bằng AI (D100). Mọi đề xuất chỉ áp dụng khi người dùng bấm. */
@Composable
fun SmartAdviceScreen(onBack: () -> Unit, viewModel: SmartAdviceViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(state.message) {
        state.message?.let { Toast.makeText(context, it, Toast.LENGTH_SHORT).show(); viewModel.consumeMessage() }
    }
    Scaffold(
        topBar = {
            BackTopBar("Gợi ý thông minh", "màn trước", onBack) {
                TextButton(onClick = viewModel::refresh, enabled = !state.loading && !state.busy) { Text("Tạo lại") }
            }
        },
    ) { padding ->
        val outcome = state.outcome
        when {
            state.loading -> Loading(Modifier.padding(padding))
            outcome == null -> Box(Modifier.padding(padding))
            else -> AdviceList(outcome, state, viewModel, PaddingValues(top = padding.calculateTopPadding(), bottom = 24.dp))
        }
    }
}

@Composable
private fun Loading(modifier: Modifier) {
    Column(modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator()
        Text("Đang phân tích chi tiêu của bạn…", modifier = Modifier.padding(top = 12.dp))
    }
}

@Composable
private fun AdviceList(outcome: AdviceOutcome, state: SmartAdviceUiState, viewModel: SmartAdviceViewModel, padding: PaddingValues) {
    val result = outcome.result
    LazyColumn(contentPadding = padding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { SourceCard(outcome) }
        if (outcome.notEnoughData) return@LazyColumn
        item {
            SectionCard("Danh mục nên thêm") {
                if (result.categories.isEmpty()) Muted("Danh mục hiện tại đã phù hợp với cách bạn ghi chép.")
                result.categories.forEach { s -> CategoryRow(s, s.name in state.appliedCategories, state.busy) { viewModel.apply(s) } }
            }
        }
        item {
            SectionCard("Ngân sách tháng gợi ý") {
                if (result.budgets.isEmpty()) Muted("Chưa có hạn mức nào cần đổi.")
                result.budgets.forEach { s -> BudgetRow(s, s.categoryId in state.appliedBudgets, state.busy) { viewModel.apply(s) } }
                val pending = result.budgets.count { it.categoryId !in state.appliedBudgets }
                if (pending > 1) {
                    Button(onClick = viewModel::applyAllBudgets, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
                        Text("Áp dụng cả $pending hạn mức")
                    }
                }
            }
        }
    }
}

@Composable
private fun SourceCard(outcome: AdviceOutcome) {
    val text = when {
        outcome.notEnoughData -> "Cần ít nhất ${AdviceInput.MIN_TRANSACTIONS} giao dịch thu/chi để gợi ý. Hãy ghi chép thêm rồi quay lại."
        outcome.provider == AiProviderId.LOCAL_HEURISTIC -> outcome.cloudError?.let {
            "Gợi ý từ luật trên máy vì AI cloud lỗi: ${it.toAiMessage()}. Bấm \"Tạo lại\" để thử lại."
        } ?: "Gợi ý từ luật trên máy (chưa có API key). Thêm API key Gemini/Claude ở Tuỳ chỉnh › AI để có gợi ý sát hơn."
        else -> "Gợi ý bởi ${outcome.provider.label} từ ${outcome.months} tháng gần nhất. Tên người, số tài khoản đã được che trước khi gửi."
    }
    SectionCard("Nhận xét") {
        outcome.result.summary.takeIf(String::isNotBlank)?.let { Text(it) }
        Muted(text)
    }
}

@Composable
private fun CategoryRow(s: CategorySuggestion, applied: Boolean, busy: Boolean, onApply: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("${s.parentName} › ${s.name}", style = MaterialTheme.typography.titleSmall)
        if (s.parentId == null) Muted("Tạo thêm nhóm cha mới \"${s.parentName}\"")
        if (s.reason.isNotBlank()) Text(s.reason, style = MaterialTheme.typography.bodyMedium)
        if (s.matchedTransactionIds.isNotEmpty()) {
            Muted("Sẽ chuyển ${s.matchedTransactionIds.size} giao dịch từ \"${s.sourceName}\" có ghi chú: ${s.keywords.joinToString(", ")}")
        }
        ApplyButton(applied, busy, "Thêm danh mục", onApply)
    }
}

@Composable
private fun BudgetRow(s: BudgetSuggestion, applied: Boolean, busy: Boolean, onApply: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(s.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text("${Money.format(s.limit)}/tháng", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        }
        Muted("Chi TB ${Money.compact(s.monthlyAverage)}/tháng · hạn mức hiện tại: ${s.currentLimit?.let(Money::compact) ?: "chưa đặt"}")
        if (s.reason.isNotBlank()) Text(s.reason, style = MaterialTheme.typography.bodyMedium)
        ApplyButton(applied, busy, "Đặt hạn mức", onApply)
    }
}

@Composable
private fun ApplyButton(applied: Boolean, busy: Boolean, label: String, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, enabled = !applied && !busy) { Text(if (applied) "Đã áp dụng" else label) }
}

@Composable
private fun Muted(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
