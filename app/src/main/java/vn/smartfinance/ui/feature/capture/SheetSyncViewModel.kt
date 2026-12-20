package vn.smartfinance.ui.feature.capture

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.data.local.entity.SheetSyncStatus
import vn.smartfinance.data.sheets.SheetSyncRepository
import vn.smartfinance.data.sheets.SheetWebhookStore
import vn.smartfinance.service.CaptureScheduler
import javax.inject.Inject

data class SheetSyncItem(val time: String, val label: String, val signedAmount: Long, val status: String)

data class SheetSyncUiState(
    val url: String = "",
    val token: String = "",
    val loaded: Boolean = false,
    val items: List<SheetSyncItem> = emptyList(),
    val message: String? = null,
)

/** Mục "Đồng bộ Google Sheets" trong màn Quét tự động (D105). */
@HiltViewModel
class SheetSyncViewModel @Inject constructor(
    private val store: SheetWebhookStore,
    private val sync: SheetSyncRepository,
    private val scheduler: CaptureScheduler,
) : ViewModel() {
    private val _state = MutableStateFlow(SheetSyncUiState())
    val state: StateFlow<SheetSyncUiState> = _state.asStateFlow()
    private val errors = CoroutineExceptionHandler { _, _ -> _state.update { it.copy(message = "Đã xảy ra lỗi") } }

    init {
        viewModelScope.launch(errors) {
            val url = store.url().orEmpty()
            val token = store.token()
            _state.update { it.copy(url = url, token = token, loaded = true) }
        }
        viewModelScope.launch(errors) {
            sync.observeRecent(RECENT_LIMIT).collect { rows ->
                val items = rows.map { r ->
                    val sign = if (r.direction == SheetSyncStatus.INCOME) 1 else -1
                    SheetSyncItem(r.formattedTime, "${r.bankCode} · ${r.description.ifBlank { r.direction }}", sign * r.amount, r.syncStatus)
                }
                _state.update { it.copy(items = items) }
            }
        }
    }

    fun save(url: String, token: String) {
        viewModelScope.launch(errors) {
            val message = when (val r = store.save(url, token)) {
                is AppResult.Failure -> (r.error as? AppError.Validation)?.reason ?: "Không lưu được Webhook"
                is AppResult.Success -> if (url.isBlank()) "Đã tắt đồng bộ Google Sheets" else {
                    scheduler.enqueueSheetSync()
                    "Đã lưu Webhook"
                }
            }
            _state.update { it.copy(url = url.trim(), token = token.trim(), message = message) }
        }
    }

    fun syncNow() {
        viewModelScope.launch(errors) {
            sync.retryFailed()
            scheduler.enqueueSheetSync()
            _state.update { it.copy(message = "Sẽ đồng bộ khi có mạng") }
        }
    }

    fun consumeMessage() = _state.update { it.copy(message = null) }

    private companion object {
        const val RECENT_LIMIT = 5
    }
}
