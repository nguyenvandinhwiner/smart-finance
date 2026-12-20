package vn.smartfinance.ui.feature.lock

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.smartfinance.domain.security.AppLockPolicy
import vn.smartfinance.domain.security.AppLockState
import vn.smartfinance.ui.components.BackTopBar
import vn.smartfinance.ui.components.ChoiceChips
import vn.smartfinance.ui.components.MessageDialog
import vn.smartfinance.ui.components.SectionCard

/** Bật/đổi/tắt mã PIN và chọn thời gian tự khoá. */
@Composable
fun SecurityScreen(onBack: () -> Unit, viewModel: SecurityViewModel = hiltViewModel()) {
    val lock by viewModel.lockState.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val step = state.step
    if (step != null) {
        BackHandler(onBack = viewModel::cancel)
        Scaffold(topBar = { BackTopBar("Mã PIN", "Huỷ", viewModel::cancel) }) { padding ->
            PinPad(
                title = stepTitle(step),
                subtitle = stepSubtitle(step),
                error = state.error,
                busy = state.busy,
                enabled = true,
                onSubmit = viewModel::submit,
                modifier = Modifier.padding(padding),
            )
        }
    } else {
        Scaffold(topBar = { BackTopBar("Bảo mật", "Cài đặt", onBack) }) { padding ->
            Column(
                Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                PinSection(lock, viewModel)
                if (lock.enabled) {
                    BiometricSection(lock, viewModel)
                    TimeoutSection(lock, viewModel::setTimeout)
                }
            }
        }
    }
    state.message?.let { MessageDialog("Bảo mật", it, onDismiss = viewModel::dismissMessage) }
}

@Composable
private fun PinSection(lock: AppLockState, viewModel: SecurityViewModel) {
    SectionCard(if (lock.enabled) "Khoá mã PIN đang bật" else "Khoá app bằng mã PIN") {
        Text(
            if (lock.enabled) {
                "Mỗi lần mở app hoặc quay lại sau một lúc, bạn cần nhập mã PIN. Trên Android 13 trở lên, ảnh xem trước trong danh sách app gần đây cũng được che."
            } else {
                "Đặt mã ${AppLockPolicy.MIN_PIN}–${AppLockPolicy.MAX_PIN} chữ số để người khác cầm máy không xem được số dư và giao dịch."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (lock.enabled) {
            OutlinedButton(onClick = viewModel::startChange, modifier = Modifier.fillMaxWidth()) { Text("Đổi mã PIN") }
            TextButton(onClick = viewModel::startDisable) { Text("Tắt khoá mã PIN", color = MaterialTheme.colorScheme.error) }
        } else {
            Button(onClick = viewModel::startSet, modifier = Modifier.fillMaxWidth()) { Text("Đặt mã PIN") }
        }
    }
}

@Composable
private fun BiometricSection(lock: AppLockState, viewModel: SecurityViewModel) {
    val context = LocalContext.current
    var status by remember { mutableStateOf(biometricStatus(context)) }
    // Người dùng có thể vừa thêm/xoá vân tay trong Cài đặt Android rồi quay lại.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { status = biometricStatus(context) }
    val ready = status == BiometricStatus.READY
    val toggle: (Boolean) -> Unit = { on ->
        if (!on) {
            viewModel.setBiometric(false)
        } else {
            // Bật phải quét thành công một lần: chắc chắn vân tay của chủ máy dùng được trước khi tin cậy nó.
            (context as? FragmentActivity)?.showBiometricPrompt(
                "Xác nhận vân tay",
                onSuccess = { viewModel.setBiometric(true) },
                onError = viewModel::showMessage,
            )
        }
    }
    SectionCard("Mở khoá bằng vân tay") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                when (status) {
                    BiometricStatus.READY -> "Chạm cảm biến để vào app thay cho nhập mã PIN."
                    BiometricStatus.NOT_ENROLLED -> "Máy chưa có vân tay nào. Thêm vân tay trong Cài đặt Android → Bảo mật rồi quay lại đây."
                    BiometricStatus.UNAVAILABLE -> "Máy này không hỗ trợ mở khoá bằng vân tay (cần Android 9 trở lên và cảm biến vân tay đạt chuẩn bảo mật)."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).padding(end = 12.dp),
            )
            Switch(checked = lock.biometricEnabled && ready, onCheckedChange = toggle, enabled = ready)
        }
    }
}

@Composable
private fun TimeoutSection(lock: AppLockState, onSelect: (Long) -> Unit) {
    SectionCard("Tự khoá khi rời app") {
        ChoiceChips(AppLockPolicy.TIMEOUT_OPTIONS.map { it to timeoutLabel(it) }, lock.timeoutMillis, onSelect)
        Text(
            "Mở app từ đầu luôn phải nhập mã PIN.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun timeoutLabel(millis: Long): String = when {
    millis == 0L -> "Ngay lập tức"
    millis < 60_000L -> "Sau ${millis / 1_000} giây"
    else -> "Sau ${millis / 60_000} phút"
}

private fun stepTitle(step: PinStep): String = when (step) {
    PinStep.VERIFY_OLD -> "Nhập mã PIN hiện tại"
    PinStep.ENTER_NEW -> "Nhập mã PIN mới"
    PinStep.CONFIRM_NEW -> "Nhập lại mã PIN mới"
    PinStep.VERIFY_DISABLE -> "Nhập mã PIN để tắt khoá"
}

private fun stepSubtitle(step: PinStep): String? = when (step) {
    PinStep.ENTER_NEW -> "${AppLockPolicy.MIN_PIN}–${AppLockPolicy.MAX_PIN} chữ số. Chọn mã khó đoán, không dùng ngày sinh."
    PinStep.CONFIRM_NEW -> "Nhập đúng mã vừa chọn để xác nhận."
    else -> null
}
