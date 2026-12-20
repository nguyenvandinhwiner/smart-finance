package vn.smartfinance.ui.feature.more

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.auth.AuthRepository
import vn.smartfinance.domain.usecase.LogoutUseCase
import vn.smartfinance.ui.components.toMessage
import javax.inject.Inject

data class LogoutUiState(
    val username: String = "",
    val busy: Boolean = false,
    /** Đồng bộ Drive trước khi đăng xuất thất bại ⇒ hỏi người dùng có vẫn đăng xuất không. */
    val syncError: String? = null,
    val error: String? = null,
    /** Đã xoá phiên ⇒ màn hình khởi động lại app về màn Đăng nhập. */
    val loggedOut: Boolean = false,
)

/** Thẻ tài khoản app (D99) ở tab Cài đặt: tên đăng nhập + Đăng xuất (đồng bộ Drive trước nếu đã kết nối). */
@HiltViewModel
class LogoutViewModel @Inject constructor(
    auth: AuthRepository,
    private val logout: LogoutUseCase,
) : ViewModel() {
    private val _state = MutableStateFlow(LogoutUiState(username = auth.current?.username.orEmpty()))
    val state: StateFlow<LogoutUiState> = _state.asStateFlow()

    private val errors = CoroutineExceptionHandler { _, _ ->
        _state.update { it.copy(busy = false, error = "Đã xảy ra lỗi không mong muốn") }
    }

    fun logout() = launchBusy {
        when (val synced = logout.syncFirst()) {
            is AppResult.Failure -> _state.update { it.copy(busy = false, syncError = synced.error.toMessage()) }
            else -> finish()
        }
    }

    /** Người dùng chọn vẫn đăng xuất dù chưa đồng bộ được (dữ liệu vẫn nằm trên máy). */
    fun logoutWithoutSync() = launchBusy { finish() }

    fun dismiss() = _state.update { it.copy(syncError = null, error = null) }

    private suspend fun finish() {
        when (val r = logout.logout()) {
            is AppResult.Success -> _state.update { it.copy(syncError = null, loggedOut = true) }
            is AppResult.Failure -> _state.update { it.copy(busy = false, error = r.error.toMessage()) }
        }
    }

    private fun launchBusy(block: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, syncError = null, error = null) }
        viewModelScope.launch(errors) { block() }
    }
}
