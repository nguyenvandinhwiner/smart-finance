package vn.smartfinance.ui.feature.auth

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
import vn.smartfinance.domain.auth.AccountPolicy
import vn.smartfinance.domain.auth.AuthRepository
import vn.smartfinance.domain.auth.LoginResult
import vn.smartfinance.ui.components.formatTime
import vn.smartfinance.ui.components.toMessage
import javax.inject.Inject

enum class AuthMode { LOGIN, REGISTER }

data class AuthUiState(
    val loading: Boolean = true,
    val mode: AuthMode = AuthMode.LOGIN,
    val username: String = "",
    val password: String = "",
    val confirm: String = "",
    val busy: Boolean = false,
    val error: String? = null,
    /** Dữ liệu từ trước khi có đăng nhập sẽ thuộc về tài khoản đăng ký đầu tiên. */
    val unclaimedData: Boolean = false,
    /** Đã ghi phiên ⇒ màn hình khởi động lại app để mở CSDL của tài khoản. */
    val signedIn: Boolean = false,
)

@HiltViewModel
class AuthViewModel @Inject constructor(private val auth: AuthRepository) : ViewModel() {
    private val _state = MutableStateFlow(AuthUiState())
    val state: StateFlow<AuthUiState> = _state.asStateFlow()

    private val errors = CoroutineExceptionHandler { _, _ ->
        _state.update { it.copy(busy = false, loading = false, error = "Đã xảy ra lỗi không mong muốn") }
    }

    init {
        viewModelScope.launch(errors) {
            val hasAccounts = auth.hasAccounts()
            val unclaimed = auth.hasUnclaimedData()
            _state.update {
                it.copy(loading = false, mode = if (hasAccounts) AuthMode.LOGIN else AuthMode.REGISTER, unclaimedData = unclaimed)
            }
        }
    }

    fun setUsername(value: String) = _state.update { it.copy(username = value.take(AccountPolicy.MAX_USERNAME), error = null) }
    fun setPassword(value: String) = _state.update { it.copy(password = value.take(AccountPolicy.MAX_PASSWORD), error = null) }
    fun setConfirm(value: String) = _state.update { it.copy(confirm = value.take(AccountPolicy.MAX_PASSWORD), error = null) }
    fun switchMode(mode: AuthMode) = _state.update { it.copy(mode = mode, password = "", confirm = "", error = null) }

    fun submit() {
        val s = _state.value
        if (s.busy) return
        val invalid = if (s.mode == AuthMode.REGISTER) {
            AccountPolicy.usernameError(s.username) ?: AccountPolicy.passwordError(s.password, s.confirm)
        } else {
            "Nhập tên đăng nhập và mật khẩu".takeIf { s.username.isBlank() || s.password.isEmpty() }
        }
        if (invalid != null) return _state.update { it.copy(error = invalid) }
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch(errors) {
            val error = if (s.mode == AuthMode.REGISTER) register(s) else login(s)
            _state.update { it.copy(busy = false, error = error, signedIn = error == null, password = if (error == null) it.password else "") }
        }
    }

    /** null = thành công. */
    private suspend fun register(s: AuthUiState): String? = when (val r = auth.register(s.username, s.password)) {
        is AppResult.Success -> null
        is AppResult.Failure -> r.error.toMessage()
    }

    private suspend fun login(s: AuthUiState): String? = when (val r = auth.login(s.username, s.password, System.currentTimeMillis())) {
        is LoginResult.Success -> null
        is LoginResult.Wrong -> "Sai tên đăng nhập hoặc mật khẩu" +
            (r.attemptsLeft?.takeIf { it in 1..WARN_ATTEMPTS }?.let { " (còn $it lần thử)" }.orEmpty())
        is LoginResult.LockedOut -> "Nhập sai nhiều lần. Thử lại sau ${formatTime(r.untilMillis)}"
        is LoginResult.Failed -> r.reason
    }

    private companion object {
        const val WARN_ATTEMPTS = 2
    }
}
