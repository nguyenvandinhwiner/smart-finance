package vn.smartfinance.ui.feature.lock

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
import vn.smartfinance.domain.security.AppLockPolicy
import vn.smartfinance.domain.security.AppLockRepository
import vn.smartfinance.domain.security.UnlockResult
import javax.inject.Inject

/** Bước đang nhập trên màn Bảo mật; null = đang xem cài đặt. */
enum class PinStep { VERIFY_OLD, ENTER_NEW, CONFIRM_NEW, VERIFY_DISABLE }

data class SecurityUiState(
    val step: PinStep? = null,
    val error: String? = null,
    val busy: Boolean = false,
    val message: String? = null,
)

@HiltViewModel
class SecurityViewModel @Inject constructor(private val lock: AppLockRepository) : ViewModel() {
    val lockState = lock.state
    private val _state = MutableStateFlow(SecurityUiState())
    val state: StateFlow<SecurityUiState> = _state.asStateFlow()
    /** Mã mới ở bước nhập lần 1, chỉ giữ trong bộ nhớ tới khi xác nhận. */
    private var pendingPin: String? = null
    private val errors = CoroutineExceptionHandler { _, _ -> _state.update { it.copy(busy = false, error = "Không lưu được mã PIN") } }

    fun startSet() = go(PinStep.ENTER_NEW)
    fun startChange() = go(PinStep.VERIFY_OLD)
    fun startDisable() = go(PinStep.VERIFY_DISABLE)
    fun cancel() { pendingPin = null; go(null) }
    fun dismissMessage() = _state.update { it.copy(message = null) }
    fun setTimeout(millis: Long) = lock.setTimeout(millis)
    fun showMessage(text: String) = _state.update { it.copy(message = text) }

    fun setBiometric(enabled: Boolean) {
        lock.setBiometricEnabled(enabled)
        if (enabled) showMessage("Đã bật mở khoá bằng vân tay. Mã PIN vẫn dùng được khi vân tay không nhận.")
    }

    fun submit(pin: String) {
        when (_state.value.step) {
            PinStep.ENTER_NEW -> enterNew(pin)
            PinStep.CONFIRM_NEW -> confirmNew(pin)
            PinStep.VERIFY_OLD -> verify { lock.unlock(pin, System.currentTimeMillis()).also { if (it == UnlockResult.Success) go(PinStep.ENTER_NEW) } }
            PinStep.VERIFY_DISABLE -> verify {
                lock.disable(pin, System.currentTimeMillis()).also { if (it == UnlockResult.Success) finish("Đã tắt khoá mã PIN") }
            }
            null -> Unit
        }
    }

    private fun enterNew(pin: String) {
        if (!AppLockPolicy.isValidPin(pin)) {
            _state.update { it.copy(error = "Mã PIN gồm ${AppLockPolicy.MIN_PIN}–${AppLockPolicy.MAX_PIN} chữ số") }
            return
        }
        pendingPin = pin
        go(PinStep.CONFIRM_NEW)
    }

    private fun confirmNew(pin: String) {
        if (pin != pendingPin) {
            pendingPin = null
            _state.update { it.copy(step = PinStep.ENTER_NEW, error = "Hai lần nhập không khớp. Nhập lại mã mới") }
            return
        }
        val wasEnabled = lockState.value.enabled
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch(errors) {
            when (lock.setPin(pin)) {
                is AppResult.Success -> finish(if (wasEnabled) "Đã đổi mã PIN" else "Đã bật khoá mã PIN")
                is AppResult.Failure -> _state.update { it.copy(busy = false, error = "Không lưu được mã PIN") }
            }
            pendingPin = null
        }
    }

    private fun verify(block: suspend () -> UnlockResult) {
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch(errors) {
            val message = unlockMessage(block())
            _state.update { it.copy(busy = false, error = message ?: it.error) }
        }
    }

    private fun go(step: PinStep?) = _state.update { it.copy(step = step, error = null, busy = false) }

    private fun finish(message: String) = _state.update { SecurityUiState(message = message) }
}
