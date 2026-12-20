package vn.smartfinance.ui.feature.quickaction

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.service.ReceiptScanReport
import vn.smartfinance.service.ReceiptScanRunner
import javax.inject.Inject

sealed interface ReceiptScanState {
    data object Idle : ReceiptScanState
    data object ChoosingRange : ReceiptScanState
    data class Running(val range: ScanRange, val done: Int = 0, val total: Int = 0) : ReceiptScanState
    data class Finished(val range: ScanRange, val report: ReceiptScanReport) : ReceiptScanState
    data class Error(val message: String) : ReceiptScanState
}

/** Nút "Quét ảnh" ở thanh dưới: chọn hôm nay / 7 ngày → OCR ảnh biên lai → báo số khoản mới, trùng, bỏ qua (D107). */
@HiltViewModel
class ReceiptScanViewModel @Inject constructor(private val runner: ReceiptScanRunner) : ViewModel() {
    private val _state = MutableStateFlow<ReceiptScanState>(ReceiptScanState.Idle)
    val state: StateFlow<ReceiptScanState> = _state.asStateFlow()

    fun hasImagePermission() = runner.hasImagePermission()

    fun chooseRange() = _state.update { if (it is ReceiptScanState.Running) it else ReceiptScanState.ChoosingRange }

    fun dismiss() = _state.update { if (it is ReceiptScanState.Running) it else ReceiptScanState.Idle }

    fun permissionDenied() {
        _state.value = ReceiptScanState.Error("Cần quyền đọc ảnh để tìm ảnh chụp biên lai. Hãy cho phép \"Tất cả ảnh\".")
    }

    fun scan(range: ScanRange) {
        if (_state.value is ReceiptScanState.Running) return
        _state.value = ReceiptScanState.Running(range)
        viewModelScope.launch {
            val result = runner.scanSince(range.startMillis(System.currentTimeMillis())) { done, total ->
                _state.value = ReceiptScanState.Running(range, done, total)
            }
            _state.value = when (result) {
                is AppResult.Success -> ReceiptScanState.Finished(range, result.data)
                is AppResult.Failure -> ReceiptScanState.Error("Không quét được ảnh. Thử lại sau.")
            }
        }
    }
}
