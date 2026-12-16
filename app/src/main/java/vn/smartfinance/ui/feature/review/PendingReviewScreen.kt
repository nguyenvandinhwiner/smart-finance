package vn.smartfinance.ui.feature.review

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.smartfinance.domain.finance.NoteSuggester
import vn.smartfinance.domain.model.Transaction
import vn.smartfinance.ui.components.AmountText
import vn.smartfinance.ui.components.BackTopBar
import vn.smartfinance.ui.components.CategoryPickerDialog
import vn.smartfinance.ui.components.ConfirmDialog
import vn.smartfinance.ui.components.formatDateTime

/** Màn Duyệt & Bổ sung ghi chú: mỗi giao dịch chờ là một thẻ, lướt ngang để chuyển. */
@Composable
fun PendingReviewScreen(onBack: () -> Unit, onEditDetails: (Long) -> Unit, viewModel: PendingReviewViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(state.message) {
        state.message?.let { snackbar.showSnackbar(it); viewModel.consumeMessage() }
    }
    Scaffold(
        topBar = { BackTopBar("Duyệt giao dịch chờ ghi chú", "Quay lại", onBack) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                state.loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                state.pending.isEmpty() -> AllDone(onBack, Modifier.align(Alignment.Center))
                else -> CardPager(state, viewModel, onEditDetails)
            }
        }
    }
}

@Composable
private fun CardPager(state: PendingReviewUiState, viewModel: PendingReviewViewModel, onEditDetails: (Long) -> Unit) {
    val pager = rememberPagerState { state.pending.size }
    Column(Modifier.fillMaxSize()) {
        Text(
            "Thẻ ${pager.currentPage + 1}/${state.pending.size} · lướt ngang để chuyển giao dịch",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(16.dp),
        )
        HorizontalPager(
            state = pager,
            contentPadding = PaddingValues(horizontal = 20.dp),
            pageSpacing = 12.dp,
            key = { index -> state.pending.getOrNull(index)?.id ?: index },
            verticalAlignment = Alignment.Top,
            modifier = Modifier.weight(1f),
        ) { page ->
            state.pending.getOrNull(page)?.let { tx ->
                ReviewCard(tx, state, viewModel, onEditDetails)
            }
        }
    }
}

@Composable
private fun ReviewCard(tx: Transaction, state: PendingReviewUiState, viewModel: PendingReviewViewModel, onEditDetails: (Long) -> Unit) {
    var note by rememberSaveable(tx.id) { mutableStateOf("") }
    var categoryId by rememberSaveable(tx.id) { mutableLongStateOf(tx.categoryId) }
    var picking by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val allowed = remember(state.categories, tx.amount) {
        state.categories.filter { PendingReviewViewModel.accepts(it.kind, tx.amount) }
    }
    val suggestions = remember(state.history, categoryId, note, tx.note) {
        (listOfNotNull(tx.note) + NoteSuggester.suggest(state.history, categoryId, note)).distinct().take(MAX_SUGGESTIONS)
    }
    Card(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AmountText(tx.amount)
            Text("${formatDateTime(tx.timestamp)} · ${state.walletNames[tx.walletId] ?: "Ví"}", style = MaterialTheme.typography.bodyMedium)
            tx.note?.let { Text("Lời nhắn gốc: $it", style = MaterialTheme.typography.bodySmall) }
            OutlinedButton(onClick = { picking = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Danh mục: ${state.categories.firstOrNull { it.id == categoryId }?.name ?: "Chọn"}")
            }
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Ghi chú (tiền dùng vào việc gì?)") },
                modifier = Modifier.fillMaxWidth(),
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(suggestions) { text -> SuggestionChip(onClick = { note = text }, label = { Text(text, maxLines = 1) }) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                TextButton(onClick = { confirmDelete = true }) { Text("Xoá") }
                TextButton(onClick = { onEditDetails(tx.id) }) { Text("Sửa chi tiết") }
                Button(onClick = { viewModel.confirm(tx, note, categoryId) }) { Text("Xác nhận") }
            }
        }
    }
    if (picking) {
        CategoryPickerDialog(allowed, categoryId, onPick = { id -> id?.let { categoryId = it } }, onDismiss = { picking = false })
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = "Xoá giao dịch?",
            text = "Dùng khi giao dịch bị nhận nhầm (vd trùng với giao dịch bạn đã nhập tay).",
            confirmLabel = "Xoá",
            onConfirm = { confirmDelete = false; viewModel.delete(tx) },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun AllDone(onBack: () -> Unit, modifier: Modifier) {
    Column(modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("🎉", style = MaterialTheme.typography.displaySmall)
        Text("Không còn giao dịch nào chờ ghi chú", style = MaterialTheme.typography.titleMedium)
        Button(onClick = onBack) { Text("Xong") }
    }
}

private const val MAX_SUGGESTIONS = 6
