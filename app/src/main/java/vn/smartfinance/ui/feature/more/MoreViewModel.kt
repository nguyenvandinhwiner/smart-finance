package vn.smartfinance.ui.feature.more

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.model.StorageMode
import vn.smartfinance.domain.repository.CloudSyncRepository
import vn.smartfinance.domain.security.AppLockRepository
import vn.smartfinance.domain.usecase.GoogleAccountUseCases
import vn.smartfinance.ui.components.toMessage
import javax.inject.Inject

data class MoreAccountState(val email: String? = null, val connected: Boolean = false, val pinEnabled: Boolean = false)

/** Thẻ tài khoản Google + trạng thái khoá PIN ở đầu tab Cài đặt. */
@HiltViewModel
class MoreViewModel @Inject constructor(
    cloud: CloudSyncRepository,
    lock: AppLockRepository,
    private val google: GoogleAccountUseCases,
) : ViewModel() {
    val account: StateFlow<MoreAccountState> = combine(cloud.observeSettings(), lock.state) { drive, pin ->
        MoreAccountState(drive.accountEmail, drive.storageMode == StorageMode.GOOGLE_DRIVE, pin.enabled)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), MoreAccountState())

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    private val errors = CoroutineExceptionHandler { _, _ -> _busy.value = false; _message.value = "Đã xảy ra lỗi không mong muốn" }

    fun onSignedIn(email: String) = run { google.connect(email).text("Đã đăng nhập $email") }
    fun signOut() = run { google.signOut().text("Đã đăng xuất. Dữ liệu vẫn được lưu trên máy.") }
    fun showMessage(text: String) = _message.update { text }
    fun dismissMessage() = _message.update { null }

    private fun run(block: suspend () -> String) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch(errors) {
            _message.value = block()
            _busy.value = false
        }
    }

    private fun AppResult<Unit>.text(success: String): String = when (this) {
        is AppResult.Success -> success
        is AppResult.Failure -> error.toMessage()
    }

    private companion object {
        const val STOP_TIMEOUT = 5_000L
    }
}
