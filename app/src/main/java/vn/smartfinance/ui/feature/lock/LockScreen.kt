package vn.smartfinance.ui.feature.lock

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import vn.smartfinance.domain.security.AppLockPolicy
import vn.smartfinance.domain.security.AppLockRepository
import vn.smartfinance.domain.security.UnlockResult
import vn.smartfinance.ui.components.ConfirmDialog
import javax.inject.Inject

@HiltViewModel
class LockViewModel @Inject constructor(private val lock: AppLockRepository) : ViewModel() {
    val lockState = lock.state
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()
    private val errors = CoroutineExceptionHandler { _, _ -> _busy.value = false; _error.value = "Không kiểm tra được mã PIN" }

    fun onBiometricSuccess() {
        _error.value = null
        lock.unlockWithBiometric()
    }

    fun showError(message: String) {
        _error.value = message
    }

    fun unlock(pin: String) {
        _busy.value = true
        viewModelScope.launch(errors) {
            _error.value = unlockMessage(lock.unlock(pin, System.currentTimeMillis()))
            _busy.value = false
        }
    }
}

/** Câu báo lỗi chung cho màn khoá và màn Bảo mật; null = đúng mã. */
internal fun unlockMessage(result: UnlockResult): String? = when (result) {
    UnlockResult.Success -> null
    is UnlockResult.Wrong -> if (result.attemptsLeft > 0) "Sai mã PIN. Còn ${result.attemptsLeft} lần thử" else "Sai mã PIN"
    is UnlockResult.LockedOut -> "Nhập sai quá nhiều lần. Thử lại sau ít phút"
    UnlockResult.Unavailable -> "Không đọc được mã PIN đã lưu. Xoá dữ liệu ứng dụng để đặt lại"
}

/** Phủ toàn màn hình khi app đang khoá. Nút Back đưa app về nền thay vì lộ nội dung phía sau. */
@Composable
fun LockScreen(viewModel: LockViewModel = hiltViewModel()) {
    val state by viewModel.lockState.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val canUseBiometric = remember(state.enabled, state.biometricEnabled) {
        AppLockPolicy.canUseBiometric(state, biometricStatus(context) == BiometricStatus.READY)
    }
    val askFingerprint = {
        activity?.showBiometricPrompt("Mở khoá Smart Finance", viewModel::onBiometricSuccess, viewModel::showError)
    }
    // Mở khoá ngay bằng vân tay khi màn khoá hiện ra; huỷ thì vẫn nhập được mã PIN.
    LaunchedEffect(canUseBiometric) { if (canUseBiometric) askFingerprint() }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showHelp by remember { mutableStateOf(false) }
    BackHandler { activity?.moveTaskToBack(true) }
    LaunchedEffect(state.lockedUntil) {
        while (System.currentTimeMillis() < state.lockedUntil) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
        now = System.currentTimeMillis()
    }
    val waitSeconds = ((state.lockedUntil - now + 999) / 1_000).coerceAtLeast(0)
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        PinPad(
            title = "Nhập mã PIN",
            subtitle = "Smart Finance đang được khoá để bảo vệ dữ liệu tài chính của bạn",
            error = if (waitSeconds > 0) "Thử lại sau $waitSeconds giây" else error,
            busy = busy,
            enabled = waitSeconds == 0L,
            onSubmit = viewModel::unlock,
            footer = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (canUseBiometric) TextButton(onClick = { askFingerprint() }) { Text("Dùng vân tay") }
                    TextButton(onClick = { showHelp = true }) { Text("Quên mã PIN?") }
                }
            },
        )
    }
    if (showHelp) {
        ConfirmDialog(
            title = "Quên mã PIN",
            text = "Mã PIN không lưu ở đâu khác nên không khôi phục được. Muốn đặt lại, vào Cài đặt Android → Ứng dụng → " +
                "Smart Finance → Bộ nhớ → Xoá dữ liệu, rồi nhập lại dữ liệu từ bản sao lưu .zip hoặc Google Drive.",
            confirmLabel = "Đã hiểu",
            onConfirm = {},
            onDismiss = { showHelp = false },
        )
    }
}
